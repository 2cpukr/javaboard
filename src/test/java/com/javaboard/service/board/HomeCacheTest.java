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

    private static final HomeCache.WidgetKey KEY = new HomeCache.WidgetKey(1L, true, 5);
    private static final HomeCache.WidgetContent CONTENT = new HomeCache.WidgetContent(List.of(), Map.of());

    @Test
    void whatWasReadBeforeABoardChangedIsNotKept() {
        var readAt = cache.generation();
        // Another request deletes a post (or makes it secret) and commits while this one is still reading.
        cache.evict(2L);
        cache.putWidget(KEY, CONTENT, readAt);
        cache.putRecent(List.of(1L, 2L), List.of(), readAt);

        assertThat(cache.widget(KEY)).isEmpty();
        assertThat(cache.recent(List.of(1L, 2L))).isEmpty();
    }

    @Test
    void whatWasReadWithNoChangeMeanwhileIsKept() {
        var readAt = cache.generation();
        cache.putWidget(KEY, CONTENT, readAt);
        cache.putRecent(List.of(1L), List.of(), readAt);

        assertThat(cache.widget(KEY)).contains(CONTENT);
        assertThat(cache.recent(List.of(1L))).isPresent();

        cache.evict(1L);
        assertThat(cache.widget(KEY)).isEmpty();
    }
}
