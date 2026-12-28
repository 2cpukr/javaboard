package com.javaboard.service.board;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A board's post count is counted once, then follows new and deleted posts until it is counted again. */
class BoardPostCountsTest {

    private final BoardPostCounts counts = new BoardPostCounts(new SettingCache(mock(SiteSettingRepository.class), Duration.ZERO));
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
    void aNoticeCountsLikeAnyPost() {
        count(1L, 10);
        counts.onArticleSaved(new ArticleSavedEvent(board(1L), 5L, null, new ArticleForm("t", "c", true), true));
        assertThat(count(1L, 99)).isEqualTo(11);
        assertThat(counted).hasValue(1);
    }

    @Test
    void boardsTogetherAreCountedInOneReadAndThenKept() {
        count(1L, 10);
        assertThat(counts.together(List.of(1L, 2L, 3L), 100, (unknown, most) -> {
            assertThat(unknown).containsExactly(2L, 3L);
            assertThat(most).isEqualTo(90);
            return List.of(2L, 2L);
        })).isEqualTo(12);
        assertThat(counts.together(List.of(1L, 2L, 3L), 100, (unknown, most) -> {
            throw new AssertionError("all are kept, the empty board too");
        })).isEqualTo(12);
    }

    @Test
    void boardsTogetherStopAtTheMostAndKeepNoPartOfACount() {
        assertThat(counts.together(List.of(1L, 2L), 3, (unknown, most) -> List.of(1L, 1L, 2L))).isEqualTo(3);
        assertThat(count(1L, 50)).as("counted when its list asks").isEqualTo(50);
        assertThat(counts.together(List.of(1L, 2L), 3, (unknown, most) -> {
            throw new AssertionError("the kept count is enough");
        })).isEqualTo(3);
    }

    @Test
    void aWholeCountOfASmallBoardIsKeptButNotThatOfABoardWithMore() {
        assertThat(counts.atMost(1L, 10, () -> 10)).isTrue();
        assertThat(counts.atMost(1L, 9, () -> {
            throw new AssertionError("the count is kept");
        })).isFalse();
        assertThat(count(1L, 99)).isEqualTo(10);

        assertThat(counts.atMost(2L, 10, () -> 11)).as("counted no further").isFalse();
        assertThat(count(2L, 50)).as("counted when its list asks").isEqualTo(50);
    }

    private static Board board(Long id) {
        var board = mock(Board.class);
        when(board.getId()).thenReturn(id);
        return board;
    }
}
