package com.javaboard.security;

import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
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
 * for no limit; going over any of them refuses the client for the minutes of the block setting, and until the window that
 * went over ends when that is later ("1일 10000": for the rest of that day), told of once. Counted in memory per server instance, with a cap on the clients tracked. Used by the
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
            this.rules = cache.of(key, RateRule::parse, RateRule.parse(defaultRules).orElseThrow());
        }

        /** The rules in force, e.g. "1분 120번". */
        public List<String> texts() {
            return RateRule.texts(rules.get(), "번");
        }

        /** Counts the request; how long until the client is under the limit again when it went over. */
        private Optional<Duration> count(String client) {
            var active = rules.get();
            counters.keySet().retainAll(active.stream().map(RateRule::window).collect(Collectors.toSet()));
            Duration wait = null;
            for (var rule : active) {
                var counter = counters.computeIfAbsent(rule.window(), window -> new WindowedCounter(window, MAX_TRACKED, clock));
                if (counter.increment(client) > rule.max()) {
                    wait = longer(wait, counter.remaining(client));
                }
            }
            return Optional.ofNullable(wait);
        }

        /** How long the client is over a rule of this limit, without counting. */
        private Optional<Duration> over(String client) {
            Duration wait = null;
            for (var rule : rules.get()) {
                var counter = counters.get(rule.window());
                if (counter != null && counter.count(client) > rule.max()) {
                    wait = longer(wait, counter.remaining(client));
                }
            }
            return Optional.ofNullable(wait);
        }
    }

    private final SettingCache cache;
    private final Clock clock;
    private final List<Limit> limits = new ArrayList<>();
    private final CachedSetting<Integer> blockMinutes;
    /** Clients that went over and are refused since. */
    private final ConcurrentHashMap<String, Block> blocked = new ConcurrentHashMap<>();

    /**
     * Refused without counting until {@code recheck} (the block minutes); from then on the limits are asked again, so a
     * limit an administrator raised lets the client in although {@code until}, the end it was told, is later.
     */
    private record Block(Instant recheck, Instant until) {
    }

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
        return minutes == 0 ? "그 기간이 지날 때까지 " + requests + " 거절"
                : minutes + "분 동안 " + requests + " 거절(넘은 기간이 더 남았으면 그 끝까지)";
    }

    /** The setting of a limit's rules. */
    public static SiteSettingDefinition rulesSetting(String key, String defaultRules, String description) {
        return new SiteSettingDefinition(key, "STRING", defaultRules, description,
                value -> RateRule.parse(value).map(RateRule::join), RateRule.INVALID);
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
     * rather than one refused after it, so going over is recorded once.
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
        var block = blocked.get(client);
        if (block != null && now.isBefore(block.recheck())) {
            return Optional.of(new Refusal(Duration.between(now, block.until()), false));
        }
        Duration over = null;
        for (var limit : counted) {
            over = longer(over, limit.count(client).orElse(null));
        }
        if (over != null) {
            return Optional.of(refuse(client, now, over));
        }
        if (block != null) {
            blocked.remove(client, block);
        }
        return Optional.empty();
    }

    /**
     * Refuses the client, over a limit for {@code over} more, from now on. It started with this request unless the client
     * is refused already: of several requests at the same moment that all went over, only one starts it.
     */
    private Refusal refuse(String client, Instant now, Duration over) {
        if (blocked.size() >= MAX_TRACKED) {
            blocked.values().removeIf(block -> !now.isBefore(block.until()));
        }
        var minutes = Duration.ofMinutes(blockMinutes.get());
        var started = new boolean[1];
        var block = blocked.compute(client, (key, current) -> {
            started[0] = current == null || !now.isBefore(current.until());
            if (started[0]) {
                return new Block(now.plus(minutes), now.plus(longer(over, minutes)));
            }
            var end = now.plus(over);
            return new Block(current.recheck(), end.isAfter(current.until()) ? end : current.until());
        });
        return new Refusal(Duration.between(now, block.until()), started[0]);
    }

    /** The longer of the two, {@code null} being none. */
    private static Duration longer(Duration one, Duration other) {
        return one == null || other != null && other.compareTo(one) > 0 ? other : one;
    }

    /**
     * Counts something the client did that is not refused by itself (e.g. a request that ended in 404); how long the client is
     * refused from now when this one took it over the limit, so it is recorded once. From then on {@link #struckOut} refuses the client:
     * until the window that went over ends, {@link #refusal} for the block minutes.
     */
    public Optional<Duration> strike(String client, Limit limit) {
        return limit.count(client).map(over -> refuse(client, clock.instant(), over))
                .filter(Refusal::started).map(Refusal::retryAfter);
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
