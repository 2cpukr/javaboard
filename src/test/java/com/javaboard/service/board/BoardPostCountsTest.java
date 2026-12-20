package com.javaboard.service.board;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A board's post count is counted once, then follows new and deleted posts until it is counted again. */
class BoardPostCountsTest {

    private final BoardPostCounts counts = new BoardPostCounts(new SettingCache(mock(SiteSettingRepository.class)), Duration.ZERO);
    private final AtomicInteger counted = new AtomicInteger();

    private long count(long boardId, long total) {
        return counts.of(boardId, () -> {
            counted.incrementAndGet();
            return total;
        });
    }

    @Test
    void addsAndTakesAwayPostsWithoutCountingAgain() {
        assertThat(count(1L, 10)).isEqualTo(10);
        assertThat(count(1L, 99)).isEqualTo(10);

        counts.onArticleSaved(new ArticleSavedEvent(board(1L), 5L, null, new ArticleForm("t", "c", false), true));
        counts.onArticleSaved(new ArticleSavedEvent(board(1L), 5L, null, new ArticleForm("t", "c", false), false));
        counts.onArticleDeleting(new ArticleDeletingEvent(2L, 6L, null, false));
        assertThat(count(1L, 99)).isEqualTo(11);

        counts.onArticleDeleting(new ArticleDeletingEvent(1L, 5L, null, false));
        counts.onArticleDeleting(new ArticleDeletingEvent(1L, 4L, null, false));
        assertThat(count(1L, 99)).isEqualTo(9);
        assertThat(counted).hasValue(1);
    }

    @Test
    void countsAgainAfterANoticeOrFlagChange() {
        count(1L, 10);
        counts.onArticleSaved(new ArticleSavedEvent(board(1L), 5L, null, new ArticleForm("t", "c", true), true));
        assertThat(count(1L, 10)).isEqualTo(10);
        counts.onArticleFlagsChanged(new ArticleFlagsChangedEvent(1L, 5L));
        assertThat(count(1L, 8)).isEqualTo(8);
        assertThat(counted).hasValue(3);
    }

    private static Board board(Long id) {
        var board = mock(Board.class);
        when(board.getId()).thenReturn(id);
        return board;
    }
}
