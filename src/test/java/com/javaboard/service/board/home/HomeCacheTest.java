package com.javaboard.service.board.home;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A home page that read its posts before a board changed does not keep them after the change forgot that board
 * (design review 02, R06): otherwise a deleted or newly secret post could stay on the home page for the whole time.
 */
class HomeCacheTest {

    private final HomeCache cache = cache();

    private static HomeCache cache() {
        var settings = mock(SiteSettingRepository.class);
        when(settings.findById(any())).thenReturn(Optional.empty());
        return new HomeCache(new SettingCache(settings, Duration.ZERO));
    }

    private static final HomeCache.ExtrasKey KEY = new HomeCache.ExtrasKey(1L, true, 5, false);
    private static final Map<String, Object> EXTRAS = Map.of("thumbnails", Map.of());
    private static final HomeCache.BoardPosts POSTS = new HomeCache.BoardPosts(true, "basic", 10, List.of(), List.of());

    @Test
    void whatWasReadBeforeABoardChangedIsNotKept() {
        var readAt = cache.generation();
        // Another request deletes a post (or makes it secret) and commits while this one is still reading.
        cache.evict(2L);
        cache.putExtras(KEY, EXTRAS, readAt);
        cache.putPosts(1L, POSTS, readAt);

        assertThat(cache.extras(KEY)).isEmpty();
        assertThat(cache.posts(1L)).isEmpty();
    }

    @Test
    void whatWasReadWithNoChangeMeanwhileIsKept() {
        var readAt = cache.generation();
        cache.putExtras(KEY, EXTRAS, readAt);
        cache.putPosts(1L, POSTS, readAt);
        cache.putPosts(2L, POSTS, readAt);

        assertThat(cache.extras(KEY)).contains(EXTRAS);
        assertThat(cache.posts(1L)).contains(POSTS);

        // Only the changed board goes: the others stay kept (design review 03, R02).
        cache.evict(1L);
        assertThat(cache.extras(KEY)).isEmpty();
        assertThat(cache.posts(1L)).isEmpty();
        assertThat(cache.posts(2L)).contains(POSTS);
    }

    @Test
    void fewerKeptPostsThanAskedForAreReadAgain() {
        cache.putPosts(1L, POSTS, cache.generation());
        assertThat(cache.posts(List.of(1L), 10, cache.generation(), missing -> {
            throw new AssertionError("kept with enough posts");
        })).containsEntry(1L, POSTS);

        var more = new HomeCache.BoardPosts(true, "basic", 20, List.of(), List.of());
        assertThat(cache.posts(List.of(1L), 20, cache.generation(), missing -> Map.of(1L, more))).containsEntry(1L, more);
        assertThat(cache.posts(1L)).contains(more);
    }

    @Test
    void homePagesMissingTheSameBoardTogetherReadItOnce() throws Exception {
        var reads = new AtomicInteger();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(9);
        try {
            long readAt = cache.generation();
            var first = pool.submit(() -> cache.posts(List.of(1L), 10, readAt, missing -> {
                started.countDown();
                await(release);
                reads.incrementAndGet();
                return Map.of(1L, POSTS);
            }));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            var waiting = new ArrayList<Future<Map<Long, HomeCache.BoardPosts>>>();
            for (int i = 0; i < 8; i++) {
                waiting.add(pool.submit(() -> cache.posts(List.of(1L, 2L), 10, readAt, missing -> {
                    assertThat(missing).as("board 1 is being read by the first page").containsExactly(2L);
                    reads.incrementAndGet();
                    return Map.of(2L, POSTS);
                })));
            }
            Thread.sleep(100);
            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).containsEntry(1L, POSTS);
            for (var page : waiting) {
                assertThat(page.get(5, TimeUnit.SECONDS)).containsEntry(1L, POSTS).containsEntry(2L, POSTS);
            }
            assertThat(reads.get()).as("board 1 once, board 2 by one or a few pages").isLessThanOrEqualTo(9);
            assertThat(cache.posts(1L)).contains(POSTS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void whenTheOtherReadFailsTheWaitingPageReadsTheBoardItself() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            long readAt = cache.generation();
            var failing = pool.submit(() -> cache.posts(List.of(3L), 10, readAt, missing -> {
                started.countDown();
                await(release);
                throw new IllegalStateException("db down");
            }));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            var waiting = pool.submit(() -> cache.posts(List.of(3L), 10, readAt, missing -> Map.of(3L, POSTS)));
            Thread.sleep(100);
            release.countDown();
            assertThat(waiting.get(5, TimeUnit.SECONDS)).containsEntry(3L, POSTS);
            assertThat(cache.posts(3L)).contains(POSTS);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> failing.get(5, TimeUnit.SECONDS))
                    .hasRootCauseInstanceOf(IllegalStateException.class);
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
