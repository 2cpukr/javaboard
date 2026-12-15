package com.javaboard.security;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.posting.RateRule;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Request limits read from site settings: each {@link Limit} is "기간 개수" rules, one per line (e.g. "1분 120"), empty
 * for no limit; going over any of them refuses the client for the minutes of the block setting (0: only until the
 * window that went over ends). Counted in memory per server instance, with a cap on the clients tracked. Used by the
 * member app ({@code AppRateLimit}) and the MCP connector ({@code McpRateLimit}), each with its own settings.
 */
public final class RateLimiter {

    public static final String TOO_MANY = "요청이 너무 많습니다. 잠시 후 다시 시도하세요.";
    private static final int MAX_TRACKED = 50_000;

    /** One kind of limit: its rules and a counter per window. */
    public final class Limit {
        private final CachedSetting<List<RateRule>> rules;
        private final ConcurrentHashMap<Duration, WindowedCounter> counters = new ConcurrentHashMap<>();

        private Limit(String key, String defaultRules) {
            this.rules = new CachedSetting<>(repository, key, RateRule::parse, RateRule.parse(defaultRules).orElseThrow(),
                    cacheTtl);
        }

        /** Counts the request; how long until the client may try again when it went over. */
        private Optional<Duration> count(String client) {
            var active = rules.get();
            counters.keySet().retainAll(active.stream().map(RateRule::window).collect(Collectors.toSet()));
            Duration wait = null;
            for (var rule : active) {
                var counter = counters.computeIfAbsent(rule.window(), window -> new WindowedCounter(window, MAX_TRACKED, clock));
                if (counter.increment(client) > rule.max()) {
                    var remaining = counter.remaining(client);
                    wait = wait == null || remaining.compareTo(wait) > 0 ? remaining : wait;
                }
            }
            return Optional.ofNullable(wait);
        }
    }

    private final SiteSettingRepository repository;
    private final Duration cacheTtl;
    private final Clock clock;
    private final List<Limit> limits = new ArrayList<>();
    private final CachedSetting<Integer> blockMinutes;
    /** Clients refused until the time given. */
    private final ConcurrentHashMap<String, Instant> blocked = new ConcurrentHashMap<>();

    public RateLimiter(SiteSettingRepository repository, String blockKey, int defaultBlockMinutes, Duration cacheTtl,
                       Clock clock) {
        this.repository = repository;
        this.cacheTtl = cacheTtl;
        this.clock = clock;
        this.blockMinutes = new CachedSetting<>(repository, blockKey,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, 1440, defaultBlockMinutes)),
                defaultBlockMinutes, cacheTtl);
    }

    /** A limit read from the setting {@code key}. */
    public Limit limit(String key, String defaultRules) {
        var limit = new Limit(key, defaultRules);
        limits.add(limit);
        return limit;
    }

    /** The setting of a limit's rules. */
    public static SiteSettingDefinition rulesSetting(String key, String defaultRules, String description) {
        return new SiteSettingDefinition(key, "STRING", defaultRules, description,
                value -> RateRule.parse(value).map(RateRule::join), RateRule.INVALID);
    }

    /** The setting of the block minutes. */
    public static SiteSettingDefinition blockSetting(String key, int defaultMinutes, String description) {
        return SiteSettingDefinition.number(key, defaultMinutes, 0, 1440, description,
                "막는 시간은 0~1440 사이의 정수여야 합니다.");
    }

    /** Counts one request of the client against these limits; how long it must wait when refused. */
    public Optional<Duration> check(String client, List<Limit> counted) {
        var now = clock.instant();
        var until = blocked.get(client);
        if (until != null) {
            if (now.isBefore(until)) {
                return Optional.of(Duration.between(now, until));
            }
            blocked.remove(client, until);
        }
        Optional<Duration> over = Optional.empty();
        for (var limit : counted) {
            var wait = limit.count(client);
            if (wait.isPresent() && (over.isEmpty() || wait.get().compareTo(over.get()) > 0)) {
                over = wait;
            }
        }
        if (over.isEmpty()) {
            return over;
        }
        int minutes = blockMinutes.get();
        if (minutes == 0) {
            return over;
        }
        if (blocked.size() >= MAX_TRACKED) {
            blocked.values().removeIf(time -> !now.isBefore(time));
        }
        var block = Duration.ofMinutes(minutes);
        blocked.put(client, now.plus(block));
        return Optional.of(block);
    }

    /** 429 with {@code Retry-After} and {@code retryAfterSeconds}. */
    public static void refuse(HttpServletRequest request, HttpServletResponse response, SecurityProblemWriter problems,
                              Duration wait) throws IOException {
        long seconds = Math.max(1, (wait.toMillis() + 999) / 1000);
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(seconds));
        problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS, TOO_MANY, Map.of("retryAfterSeconds", seconds));
    }

    /** Drops the kept copy of a changed setting of this limiter. */
    public void onSaved(String key) {
        if (blockMinutes.key().equals(key)) {
            blockMinutes.evict();
        }
        limits.stream().filter(limit -> limit.rules.key().equals(key)).forEach(limit -> limit.rules.evict());
    }
}
