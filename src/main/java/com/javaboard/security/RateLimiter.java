package com.javaboard.security;

import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.posting.RateRule;
import com.javaboard.service.ratelimit.RequestRule;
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
 * Request limits read from site settings: each {@link Limit} is "기간 개수" rules ({@link RequestRule}), one per line (e.g. "1분 120"), empty
 * for no limit; going over any of them refuses the client for the minutes of the block setting (0: only until the
 * window that went over ends). Counted in memory per server instance, with a cap on the clients tracked. Used by the
 * member app ({@code AppRateLimit}) and the MCP connector ({@code McpRateLimit}), each with its own settings.
 */
public final class RateLimiter {

    public static final String TOO_MANY = "요청이 너무 많습니다. 잠시 후 다시 시도하세요.";
    private static final int MAX_TRACKED = 50_000;

    /** One kind of limit: its rules and a counter per window. */
    public final class Limit {
        private final CachedSetting<List<RequestRule>> rules;
        private final ConcurrentHashMap<Duration, WindowedCounter> counters = new ConcurrentHashMap<>();

        private Limit(String key, String defaultRules) {
            this.rules = cache.of(key, RequestRule::parse, RequestRule.parse(defaultRules).orElseThrow());
        }

        /** The rules in force, e.g. "1분 120번". */
        public List<String> texts() {
            return RateRule.texts(rules.get().stream().map(RequestRule::rule).toList(), "번");
        }

        /** Counts the request; how long until the client may try again when it went over. */
        private Optional<Refusal> count(String client) {
            var active = rules.get();
            counters.keySet().retainAll(active.stream().map(line -> line.rule().window()).collect(Collectors.toSet()));
            Duration wait = null;
            boolean started = false;
            boolean alerts = false;
            for (var line : active) {
                var rule = line.rule();
                var counter = counters.computeIfAbsent(rule.window(), window -> new WindowedCounter(window, MAX_TRACKED, clock));
                long count = counter.increment(client);
                if (count > rule.max()) {
                    started |= count == rule.max() + 1;
                    alerts |= line.alerts();
                    var remaining = counter.remaining(client);
                    wait = wait == null || remaining.compareTo(wait) > 0 ? remaining : wait;
                }
            }
            return wait == null ? Optional.empty() : Optional.of(new Refusal(wait, started, alerts));
        }

        /** How long the client is over a rule of this limit, without counting. */
        private Optional<Duration> over(String client) {
            Duration wait = null;
            for (var line : rules.get()) {
                var rule = line.rule();
                var counter = counters.get(rule.window());
                if (counter != null && counter.count(client) > rule.max()) {
                    var remaining = counter.remaining(client);
                    wait = wait == null || remaining.compareTo(wait) > 0 ? remaining : wait;
                }
            }
            return Optional.ofNullable(wait);
        }
    }

    private final SettingCache cache;
    private final Clock clock;
    private final List<Limit> limits = new ArrayList<>();
    private final CachedSetting<Integer> blockMinutes;
    /** Clients refused until the time given. */
    private final ConcurrentHashMap<String, Instant> blocked = new ConcurrentHashMap<>();

    public RateLimiter(SettingCache cache, String blockKey, int defaultBlockMinutes, Clock clock) {
        this.cache = cache;
        this.clock = clock;
        this.blockMinutes = cache.number(blockNumber(blockKey, defaultBlockMinutes));
    }

    /** A limit read from the setting {@code key}. */
    public Limit limit(String key, String defaultRules) {
        var limit = new Limit(key, defaultRules);
        limits.add(limit);
        return limit;
    }

    /** What going over does to {@code requests} ("사이트 요청"), as administrators read it. */
    public String outcome(String requests) {
        int minutes = blockMinutes.get();
        return minutes == 0 ? "그 기간이 지날 때까지 " + requests + " 거절" : minutes + "분 동안 " + requests + " 거절";
    }

    /** The setting of a limit's rules. */
    public static SiteSettingDefinition rulesSetting(String key, String defaultRules, String description) {
        return new SiteSettingDefinition(key, RequestRule.TYPE, defaultRules, description,
                value -> RequestRule.parse(value).map(RequestRule::join), RequestRule.INVALID);
    }

    private static NumberSetting blockNumber(String key, int defaultMinutes) {
        return new NumberSetting(key, defaultMinutes, 0, 1440);
    }

    /** The setting of the block minutes. */
    public static SiteSettingDefinition blockSetting(String key, int defaultMinutes, String description) {
        return blockNumber(key, defaultMinutes).definition(description, "막는 시간은 0~1440 사이의 정수여야 합니다.");
    }

    /**
     * A refused request: how long the client must wait, and whether this request is the one that went over a limit
     * (the first over it in that window) rather than one refused after it, so going over is recorded once.
     * {@code alerts}: a rule it is over is one administrators are told of ({@link RequestRule}).
     */
    public record Refusal(Duration retryAfter, boolean started, boolean alerts) {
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
                return Optional.of(new Refusal(Duration.between(now, until), false, false));
            }
            blocked.remove(client, until);
        }
        Duration over = null;
        boolean started = false;
        boolean alerts = false;
        for (var limit : counted) {
            var refused = limit.count(client);
            if (refused.isPresent()) {
                started |= refused.get().started();
                alerts |= refused.get().alerts();
                over = over == null || refused.get().retryAfter().compareTo(over) > 0 ? refused.get().retryAfter() : over;
            }
        }
        if (over == null) {
            return Optional.empty();
        }
        int minutes = blockMinutes.get();
        if (minutes == 0) {
            return Optional.of(new Refusal(over, started, alerts));
        }
        var block = Duration.ofMinutes(minutes);
        return Optional.of(new Refusal(block, block(client, now, block), alerts));
    }

    /**
     * Refuses the client for {@code block} from now, unless it is refused already. True for the one request that started
     * it: of several requests at the same moment that all went over, only one does, so going over is recorded once.
     */
    private boolean block(String client, Instant now, Duration block) {
        if (blocked.size() >= MAX_TRACKED) {
            blocked.values().removeIf(time -> !now.isBefore(time));
        }
        var until = now.plus(block);
        var started = new boolean[1];
        blocked.compute(client, (key, current) -> {
            started[0] = current == null || !now.isBefore(current);
            return started[0] ? until : current;
        });
        return started[0];
    }

    /**
     * Counts something the client did that is not refused by itself (e.g. a request that ended in 404); the refusal of the client
     * from now on when this one took it over the limit, so it is recorded once. From then on {@link #struckOut} refuses the client:
     * for the block minutes, or until the window that went over ends when those are 0.
     */
    public Optional<Refusal> strike(String client, Limit limit) {
        var over = limit.count(client);
        if (over.isEmpty()) {
            return Optional.empty();
        }
        int minutes = blockMinutes.get();
        if (minutes == 0) {
            return over.filter(Refusal::started);
        }
        var block = Duration.ofMinutes(minutes);
        return block(client, clock.instant(), block) ? Optional.of(new Refusal(block, true, over.get().alerts())) : Optional.empty();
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
}
