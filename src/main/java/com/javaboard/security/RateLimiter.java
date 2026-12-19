package com.javaboard.security;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.posting.RateRule;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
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
        private Optional<Refusal> count(String client) {
            var active = rules.get();
            counters.keySet().retainAll(active.stream().map(RateRule::window).collect(Collectors.toSet()));
            Duration wait = null;
            boolean started = false;
            for (var rule : active) {
                var counter = counters.computeIfAbsent(rule.window(), window -> new WindowedCounter(window, MAX_TRACKED, clock));
                long count = counter.increment(client);
                if (count > rule.max()) {
                    started |= count == rule.max() + 1;
                    var remaining = counter.remaining(client);
                    wait = wait == null || remaining.compareTo(wait) > 0 ? remaining : wait;
                }
            }
            return wait == null ? Optional.empty() : Optional.of(new Refusal(wait, started));
        }

        /** How long the client is over a rule of this limit, without counting. */
        private Optional<Duration> over(String client) {
            Duration wait = null;
            for (var rule : rules.get()) {
                var counter = counters.get(rule.window());
                if (counter != null && counter.count(client) > rule.max()) {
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

    /**
     * A refused request: how long the client must wait, and whether this request is the one that went over a limit
     * (the first over it in that window) rather than one refused after it, so going over is recorded once.
     */
    public record Refusal(Duration retryAfter, boolean started) {
    }

    /** Counts one request of the client against these limits; how long it must wait when refused. */
    public Optional<Duration> check(String client, List<Limit> counted) {
        return refusal(client, counted).map(Refusal::retryAfter);
    }

    /** Like {@link #check}, saying also whether this request went over ({@link Refusal#started()}). */
    public Optional<Refusal> refusal(String client, List<Limit> counted) {
        var now = clock.instant();
        var until = blocked.get(client);
        if (until != null) {
            if (now.isBefore(until)) {
                return Optional.of(new Refusal(Duration.between(now, until), false));
            }
            blocked.remove(client, until);
        }
        Duration over = null;
        boolean started = false;
        for (var limit : counted) {
            var refused = limit.count(client);
            if (refused.isPresent()) {
                started |= refused.get().started();
                over = over == null || refused.get().retryAfter().compareTo(over) > 0 ? refused.get().retryAfter() : over;
            }
        }
        if (over == null) {
            return Optional.empty();
        }
        int minutes = blockMinutes.get();
        if (minutes == 0) {
            return Optional.of(new Refusal(over, started));
        }
        if (blocked.size() >= MAX_TRACKED) {
            blocked.values().removeIf(time -> !now.isBefore(time));
        }
        var block = Duration.ofMinutes(minutes);
        blocked.put(client, now.plus(block));
        return Optional.of(new Refusal(block, true));
    }

    /**
     * Counts something the client did that is not refused by itself (e.g. a request that ended in 404); true when this
     * one took the client over the limit, so it is recorded once. From then on {@link #struckOut} refuses the client:
     * for the block minutes, or until the window that went over ends when those are 0.
     */
    public boolean strike(String client, Limit limit) {
        var over = limit.count(client);
        if (over.isEmpty()) {
            return false;
        }
        int minutes = blockMinutes.get();
        if (minutes > 0) {
            var now = clock.instant();
            if (blocked.size() >= MAX_TRACKED) {
                blocked.values().removeIf(time -> !now.isBefore(time));
            }
            blocked.put(client, now.plus(Duration.ofMinutes(minutes)));
        }
        return minutes > 0 || over.get().started();
    }

    /** How long the client must still wait after going over a {@link #strike} limit, without counting anything. */
    public Optional<Duration> struckOut(String client, Limit limit) {
        return limit.over(client);
    }

    /** 429 with {@code Retry-After} and {@code retryAfterSeconds}. */
    public static void refuse(HttpServletRequest request, HttpServletResponse response, SecurityProblemWriter problems,
                              Duration wait) throws IOException {
        long seconds = seconds(wait);
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(seconds));
        problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS, TOO_MANY, Map.of("retryAfterSeconds", seconds));
    }

    /** The wait as whole seconds for {@code Retry-After}, at least 1. */
    public static long seconds(Duration wait) {
        return Math.max(1, (wait.toMillis() + 999) / 1000);
    }

    /** The signed-in account's id (counted by account), otherwise null (counted by address). */
    public static Long signedInMember() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) {
            return principal.getUserId();
        }
        return null;
    }

    /** Drops the kept copy of a changed setting of this limiter. */
    public void onSaved(String key) {
        if (blockMinutes.key().equals(key)) {
            blockMinutes.evict();
        }
        limits.stream().filter(limit -> limit.rules.key().equals(key)).forEach(limit -> limit.rules.evict());
    }
}
