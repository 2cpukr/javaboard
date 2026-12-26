package com.javaboard.service.searchlimit;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.exception.SearchBusyException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.traffic.BusyTimes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Only so many searches run at once, the next waits a while and is then refused; the same search runs once. */
class SearchRunsTest {

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final CountDownLatch release = new CountDownLatch(1);

    @AfterEach
    void end() {
        release.countDown();
        pool.shutdownNow();
    }

    private final BusyTimes times = mock(BusyTimes.class);

    private SearchRuns runs(String limit, Duration wait) {
        var settings = mock(SiteSettingRepository.class);
        when(settings.findById(any())).thenReturn(Optional.of(new SiteSetting(SearchRuns.KEY, limit, "NUMBER", "")));
        when(times.searches(anyInt())).thenAnswer(usual -> usual.getArgument(0));
        return new SearchRuns(new SettingCache(settings, Duration.ZERO), times, wait);
    }

    /** Starts {@code count} different searches that run until released. */
    private void start(SearchRuns runs, int count) throws Exception {
        var started = new CountDownLatch(count);
        for (int i = 0; i < count; i++) {
            int search = i;
            pool.submit(() -> runs.run("held " + search, false, Optional::empty, () -> {
                started.countDown();
                await(release);
                return search;
            }));
        }
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void oneSearchTooManyIsRefusedAfterWaitingAndAKeptOneIsNot() throws Exception {
        var runs = runs("2", Duration.ofMillis(100));
        start(runs, 2);
        assertThatThrownBy(() -> runs.run("third", false, Optional::empty, () -> 3)).isInstanceOf(SearchBusyException.class)
                .hasMessageContaining("잠시 뒤 다시");
        assertThat(runs.run("kept", false, () -> Optional.of(4), () -> 5)).as("nothing to run").isEqualTo(4);
    }

    @Test
    void aSearchThatWaitedRunsWhenAnotherEnds() throws Exception {
        var runs = runs("1", Duration.ofSeconds(5));
        start(runs, 1);
        var next = pool.submit(() -> runs.run("next", false, Optional::empty, () -> 7));
        Thread.sleep(50);
        assertThat(next.isDone()).isFalse();
        release.countDown();
        assertThat(next.get(5, TimeUnit.SECONDS)).isEqualTo(7);
        assertThatThrownBy(() -> runs.run("failing", false, Optional::empty, () -> {
            throw new IllegalStateException("db");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(runs.run("after", false, Optional::empty, () -> 8)).as("a failed search gives its turn back").isEqualTo(8);
    }

    @Test
    void aSearchTheDatabaseStoppedIsRefusedWithWhatToDoAndGivesItsTurnBack() {
        var runs = runs("1", Duration.ZERO);
        assertThatThrownBy(() -> runs.run("slow", true, Optional::empty, () -> {
            throw new QueryTimeoutException("stopped");
        })).isInstanceOf(SearchBusyException.class).hasMessage(SearchBusyException.TOO_LONG);
        assertThat(runs.run("after", true, Optional::empty, () -> 8)).isEqualTo(8);
    }

    @Test
    void zeroIsNoLimit() throws Exception {
        var runs = runs("0", Duration.ZERO);
        start(runs, 8);
        assertThat(runs.run("ninth", false, Optional::empty, () -> 9)).isEqualTo(9);
    }

    @Test
    void theSameSearchAskedTogetherRunsOnce() throws Exception {
        var runs = runs("1", Duration.ofMillis(50));
        var ran = new AtomicInteger();
        var started = new CountDownLatch(1);
        var answers = new ArrayList<Future<Integer>>();
        answers.add(pool.submit(() -> runs.run("same", false, Optional::empty, () -> {
            started.countDown();
            await(release);
            return ran.incrementAndGet();
        })));
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        for (int i = 0; i < 9; i++) {
            answers.add(pool.submit(() -> runs.run("same", false, Optional::empty, ran::incrementAndGet)));
        }
        Thread.sleep(200);
        release.countDown();
        for (var answer : answers) {
            assertThat(answer.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        }
        assertThat(ran).hasValue(1);
    }

    @Test
    void whileBusyFewerRunAndVisitorsAreRefusedSooner() throws Exception {
        var runs = runs("5", Duration.ofSeconds(20));
        when(times.busy()).thenReturn(true);
        when(times.searches(5)).thenReturn(1);
        start(runs, 1);
        long asked = System.nanoTime();
        assertThatThrownBy(() -> runs.run("visitor", false, Optional::empty, () -> 2)).isInstanceOf(SearchBusyException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - asked)).isLessThan(Duration.ofSeconds(10));
    }

    @Test
    void whileBusyAMembersSearchGoesBeforeAVisitorsThatWaitedLonger() throws Exception {
        var runs = runs("1", Duration.ofSeconds(5));
        when(times.busy()).thenReturn(true);
        start(runs, 1);
        var order = new CopyOnWriteArrayList<String>();
        var visitor = pool.submit(() -> runs.run("visitor", false, Optional::empty, () -> order.add("visitor")));
        Thread.sleep(100);
        var member = pool.submit(() -> runs.run("member", true, Optional::empty, () -> order.add("member")));
        Thread.sleep(100);
        release.countDown();
        member.get(5, TimeUnit.SECONDS);
        visitor.get(5, TimeUnit.SECONDS);
        assertThat(order).containsExactly("member", "visitor");
    }
}
