package com.javaboard.service.searchlimit;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.exception.SearchBusyException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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

    private static SearchRuns runs(String limit, Duration wait) {
        var settings = mock(SiteSettingRepository.class);
        when(settings.findById(any())).thenReturn(Optional.of(new SiteSetting(SearchRuns.KEY, limit, "NUMBER", "")));
        return new SearchRuns(new SettingCache(settings, Duration.ZERO), wait);
    }

    /** Starts {@code count} different searches that run until released. */
    private void start(SearchRuns runs, int count) throws Exception {
        var started = new CountDownLatch(count);
        for (int i = 0; i < count; i++) {
            int search = i;
            pool.submit(() -> runs.run("held " + search, Optional::empty, () -> {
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
        assertThatThrownBy(() -> runs.run("third", Optional::empty, () -> 3)).isInstanceOf(SearchBusyException.class)
                .hasMessageContaining("잠시 뒤 다시");
        assertThat(runs.run("kept", () -> Optional.of(4), () -> 5)).as("nothing to run").isEqualTo(4);
    }

    @Test
    void aSearchThatWaitedRunsWhenAnotherEnds() throws Exception {
        var runs = runs("1", Duration.ofSeconds(5));
        start(runs, 1);
        var next = pool.submit(() -> runs.run("next", Optional::empty, () -> 7));
        Thread.sleep(50);
        assertThat(next.isDone()).isFalse();
        release.countDown();
        assertThat(next.get(5, TimeUnit.SECONDS)).isEqualTo(7);
        assertThatThrownBy(() -> runs.run("failing", Optional::empty, () -> {
            throw new IllegalStateException("db");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(runs.run("after", Optional::empty, () -> 8)).as("a failed search gives its turn back").isEqualTo(8);
    }

    @Test
    void aSearchTheDatabaseStoppedIsRefusedWithWhatToDoAndGivesItsTurnBack() {
        var runs = runs("1", Duration.ZERO);
        assertThatThrownBy(() -> runs.run("slow", Optional::empty, () -> {
            throw new QueryTimeoutException("stopped");
        })).isInstanceOf(SearchBusyException.class).hasMessage(SearchBusyException.TOO_LONG);
        assertThat(runs.run("after", Optional::empty, () -> 8)).isEqualTo(8);
    }

    @Test
    void zeroIsNoLimit() throws Exception {
        var runs = runs("0", Duration.ZERO);
        start(runs, 8);
        assertThat(runs.run("ninth", Optional::empty, () -> 9)).isEqualTo(9);
    }

    @Test
    void theSameSearchAskedTogetherRunsOnce() throws Exception {
        var runs = runs("1", Duration.ofMillis(50));
        var ran = new AtomicInteger();
        var started = new CountDownLatch(1);
        var answers = new ArrayList<Future<Integer>>();
        answers.add(pool.submit(() -> runs.run("same", Optional::empty, () -> {
            started.countDown();
            await(release);
            return ran.incrementAndGet();
        })));
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        for (int i = 0; i < 9; i++) {
            answers.add(pool.submit(() -> runs.run("same", Optional::empty, ran::incrementAndGet)));
        }
        Thread.sleep(200);
        release.countDown();
        for (var answer : answers) {
            assertThat(answer.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        }
        assertThat(ran).hasValue(1);
    }
}
