package com.javaboard.security;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Going over a limit starts one block, told of once, however many requests come at the same time. */
class RateLimiterTest {

    private static final int THREADS = 16;

    private final MutableClock clock = new MutableClock();
    private RateLimiter limiter;
    private RateLimiter.Limit limit;

    @BeforeEach
    void limitOfFive() {
        var settings = mock(SiteSettingRepository.class);
        when(settings.findById(any())).thenReturn(Optional.empty());
        limiter = new RateLimiter(new SettingCache(settings, Duration.ZERO), "test.block_minutes", 5, clock);
        limit = limiter.limit("test.rate_limits", "1분 5");
    }

    @Test
    void requestsAtTheSameTimeStartOneBlock() throws Exception {
        var refused = together(() -> limiter.refusal("client", List.of(limit)));
        assertThat(refused.stream().flatMap(Optional::stream).filter(RateLimiter.Refusal::started)).hasSize(1);

        clock.advance(Duration.ofMinutes(6));
        var again = together(() -> limiter.refusal("client", List.of(limit)));
        assertThat(again.stream().flatMap(Optional::stream).filter(RateLimiter.Refusal::started)).as("the next block").hasSize(1);
    }

    @Test
    void strikesAtTheSameTimeStartOneBlock() throws Exception {
        assertThat(together(() -> limiter.strike("client", limit)).stream().flatMap(Optional::stream))
                .containsExactly(new RateLimiter.Refusal(Duration.ofMinutes(5), true, true));
    }

    /** User decision 2026-12-28: every line refuses, and only the checked ones are told of. */
    @Test
    void onlyTheCheckedLineIsToldOf() {
        var lines = limiter.limit("test.alert_limits", "1분 2 알림 없음\n1시간 4");
        assertThat(over(lines)).as("over the short one").containsExactly(false);
        clock.advance(Duration.ofMinutes(6));
        assertThat(over(lines)).as("over the hour too").containsExactly(true);
        clock.advance(Duration.ofMinutes(6));
        assertThat(over(lines)).as("still over the hour").containsExactly(true);

        var together = limiter.limit("test.other_limits", "1시간 1 알림 없음");
        limiter.refusal("other", List.of(together, limit));
        assertThat(limiter.refusal("other", List.of(together, limit)).orElseThrow().alerts()).isFalse();
    }

    @Test
    void strikesOverAnUncheckedLineAreNotToldOf() {
        var lines = limiter.limit("test.strike_limits", "1분 1 알림 없음");
        assertThat(limiter.strike("client", lines)).isEmpty();
        assertThat(limiter.strike("client", lines).orElseThrow().alerts()).isFalse();
    }

    /** Three requests; whether each one that started a block is told of. */
    private List<Boolean> over(RateLimiter.Limit lines) {
        return java.util.stream.IntStream.range(0, 3).mapToObj(i -> limiter.refusal("client", List.of(lines)))
                .flatMap(Optional::stream).filter(RateLimiter.Refusal::started).map(RateLimiter.Refusal::alerts).toList();
    }

    private static <T> List<T> together(Callable<T> request) throws Exception {
        var start = new CyclicBarrier(THREADS);
        try (var pool = Executors.newFixedThreadPool(THREADS)) {
            var running = new ArrayList<java.util.concurrent.Future<T>>();
            for (int i = 0; i < THREADS; i++) {
                running.add(pool.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            var results = new ArrayList<T>();
            for (var each : running) {
                results.add(each.get());
            }
            return results;
        }
    }
}
