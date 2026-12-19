package com.javaboard.service.board;

import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
        return new HomeCache(settings, Duration.ZERO);
    }

    private static final HomeCache.ExtrasKey KEY = new HomeCache.ExtrasKey(1L, true);
    private static final Map<String, Object> EXTRAS = Map.of("thumbnails", Map.of());
    private static final HomeCache.BoardPosts POSTS = new HomeCache.BoardPosts(true, "basic", List.of());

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
}
