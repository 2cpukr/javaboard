package com.javaboard.service.board;

import com.javaboard.exception.PostNotFoundException;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.traffic.BusyTimes;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.CannotCreateTransactionException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VisitorCacheTest {

    private final BusyTimes times = mock(BusyTimes.class);
    private final NewTransaction transaction = mock(NewTransaction.class);

    /** The cache of a site that is busy or not, with these ages of a copy in seconds. */
    private VisitorCache cache(boolean busy, int calmSeconds, int busySeconds) {
        state(busy, Duration.ofSeconds(busy ? busySeconds : calmSeconds));
        when(times.longestCopyAge()).thenReturn(Duration.ofSeconds(Math.max(calmSeconds, busySeconds)));
        when(transaction.get(any())).thenAnswer(call -> call.<Supplier<?>>getArgument(0).get());
        return new VisitorCache(times, transaction, true);
    }

    private void state(boolean busy, Duration age) {
        when(times.busy()).thenReturn(busy);
        when(times.visitorCopyAge()).thenReturn(age);
    }

    @Test
    void keepsWhatVisitorsSeeForAFewSecondsPerKindAndParts() {
        var cache = cache(false, 60, 60);
        var loads = new AtomicInteger();
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 1)).isEqualTo(1);
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 1)).as("kept").isEqualTo(1);
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 2)).as("another page").isEqualTo(2);
        assertThat(cache.<Integer>get("comments", loads::incrementAndGet, 1L, 1)).as("another kind").isEqualTo(3);
    }

    @Test
    void zeroReadsEveryTime() {
        var cache = cache(false, 0, 60);
        var loads = new AtomicInteger();
        cache.get("post", loads::incrementAndGet, 7L);
        cache.get("post", loads::incrementAndGet, 7L);
        assertThat(loads).hasValue(2);
    }

    @Test
    void requestsForTheSamePageTogetherReadOnceAndOtherPagesDoNotWait() throws Exception {
        var cache = cache(false, 60, 60);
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
        var cache = cache(false, 60, 60);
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

    @Test
    void aCopyOfQuietTimesIsShownForLongerOnceTheSiteIsBusy() throws Exception {
        var cache = cache(false, 60, 60);
        var loads = new AtomicInteger();
        state(false, Duration.ofMillis(20));
        assertThat(cache.<Integer>get("post", loads::incrementAndGet, 1L)).isEqualTo(1);
        Thread.sleep(30);
        state(true, Duration.ofMinutes(1));
        assertThat(cache.<Integer>get("post", loads::incrementAndGet, 1L)).as("too old before, not now").isEqualTo(1);
        state(false, Duration.ofMillis(20));
        assertThat(cache.<Integer>get("post", loads::incrementAndGet, 1L)).as("quiet again").isEqualTo(2);
    }

    @Test
    void whileBusyOneRequestRenewsACopyBeforeItsTimeIsOverAndTheOthersDoNotWait() throws Exception {
        var cache = cache(true, 60, 60);
        state(true, Duration.ofSeconds(2));
        assertThat(cache.<Integer>get("post", () -> 1, 1L)).isEqualTo(1);
        Thread.sleep(1_600);
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newSingleThreadExecutor();
        try {
            var renewing = pool.submit(() -> cache.<Integer>get("post", () -> {
                started.countDown();
                await(release);
                return 2;
            }, 1L));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(cache.<Integer>get("post", () -> 3, 1L)).as("the copy, at once").isEqualTo(1);
            release.countDown();
            assertThat(renewing.get(5, TimeUnit.SECONDS)).isEqualTo(2);
            assertThat(cache.<Integer>get("post", () -> 4, 1L)).isEqualTo(2);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void whileBusyACopyStaysWhenTheDatabaseDoesNotAnswerButNotWhenThePostIsGone() throws Exception {
        var cache = cache(true, 60, 60);
        state(true, Duration.ofSeconds(4));
        cache.get("post", () -> 1, 1L);
        Thread.sleep(3_050);
        assertThat(cache.<Integer>get("post", () -> {
            throw new CannotCreateTransactionException("no connection");
        }, 1L)).isEqualTo(1);
        assertThatThrownBy(() -> cache.get("post", () -> {
            throw new PostNotFoundException();
        }, 1L)).isInstanceOf(PostNotFoundException.class);
    }

    @Test
    void whatIsReadAfreshInQuietTimesIsKeptOnlyWhileBusy() {
        var cache = cache(false, 60, 60);
        var loads = new AtomicInteger();
        cache.whenBusy("panels", loads::incrementAndGet, 1L);
        assertThat(cache.<Integer>whenBusy("panels", loads::incrementAndGet, 1L)).isEqualTo(2);
        state(true, Duration.ofMinutes(1));
        assertThat(cache.<Integer>whenBusy("panels", loads::incrementAndGet, 1L)).isEqualTo(3);
        assertThat(cache.<Integer>whenBusy("panels", loads::incrementAndGet, 1L)).isEqualTo(3);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
