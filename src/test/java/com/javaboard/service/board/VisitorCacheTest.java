package com.javaboard.service.board;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VisitorCacheTest {

    @Test
    void keepsWhatVisitorsSeeForAFewSecondsPerKindAndParts() {
        var cache = new VisitorCache(Duration.ofMinutes(1));
        var loads = new AtomicInteger();
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 1)).isEqualTo(1);
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 1)).as("kept").isEqualTo(1);
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 2)).as("another page").isEqualTo(2);
        assertThat(cache.<Integer>get("comments", loads::incrementAndGet, 1L, 1)).as("another kind").isEqualTo(3);
    }

    @Test
    void zeroReadsEveryTime() {
        var cache = new VisitorCache(Duration.ZERO);
        var loads = new AtomicInteger();
        cache.get("post", loads::incrementAndGet, 7L);
        cache.get("post", loads::incrementAndGet, 7L);
        assertThat(loads).hasValue(2);
    }

    @Test
    void requestsForTheSamePageTogetherReadOnceAndOtherPagesDoNotWait() throws Exception {
        var cache = new VisitorCache(Duration.ofMinutes(1));
        var loads = new AtomicInteger();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(9);
        try {
            var first = pool.submit(() -> cache.<Integer>get("post", () -> {
                started.countDown();
                await(release);
                return loads.incrementAndGet();
            }, 7L));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            var waiting = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 8; i++) {
                waiting.add(pool.submit(() -> cache.<Integer>get("post", loads::incrementAndGet, 7L)));
            }
            // Another page is read at once while the first read is still under way.
            assertThat(cache.<Integer>get("post", () -> 100, 8L)).isEqualTo(100);
            Thread.sleep(100);
            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo(1);
            for (var request : waiting) {
                assertThat(request.get(5, TimeUnit.SECONDS)).isEqualTo(1);
            }
            assertThat(loads).hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void whenTheReadFailsTheWaitingRequestsReadForThemselves() throws Exception {
        var cache = new VisitorCache(Duration.ofMinutes(1));
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var failing = pool.submit(() -> cache.<Integer>get("post", () -> {
                started.countDown();
                await(release);
                throw new IllegalStateException("db down");
            }, 9L));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            var waiting = pool.submit(() -> cache.<Integer>get("post", () -> 2, 9L));
            Thread.sleep(100);
            release.countDown();
            assertThatThrownBy(() -> failing.get(5, TimeUnit.SECONDS)).hasRootCauseInstanceOf(IllegalStateException.class);
            assertThat(waiting.get(5, TimeUnit.SECONDS)).isEqualTo(2);
            assertThat(cache.<Integer>get("post", () -> 3, 9L)).as("the waiter's own read is kept").isEqualTo(2);
        } finally {
            pool.shutdownNow();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
