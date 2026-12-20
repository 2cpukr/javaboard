package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoardListPagesTest {

    private final ArticleSummaryRepository summaries = mock(ArticleSummaryRepository.class);
    private final BoardPostCounts counts = mock(BoardPostCounts.class);
    private final BoardListPages pages = new BoardListPages(summaries, mock(ArticleRepository.class), counts,
            mock(com.javaboard.service.wordfilter.WordFilter.class));
    private final Board board = mock(Board.class);

    @Test
    void nearTheFrontAPageIsOneQuery() {
        var page = PageRequest.of(0, 20);
        var posts = List.of(post(1L));
        when(summaries.findByBoardAndNoticeFalse(board, page)).thenReturn(posts);
        when(counts.of(any(), any())).thenReturn(1L);
        assertThat(pages.page(board, page).getContent()).extracting(ArticleSummary::getId).containsExactly(1L);
        verify(summaries, never()).findPlainListIds(any(), any());
    }

    @Test
    void deeperInTheIdsComeFromTheIndexFirstAndThePostsKeepTheirOrder() {
        var page = PageRequest.of(BoardListPages.DEEP_OFFSET / 20, 20);
        when(summaries.findPlainListIds(board, PageRequest.of(page.getPageNumber(), 20))).thenReturn(List.of(9L, 3L, 5L));
        var posts = List.of(post(3L), post(5L), post(9L));
        when(summaries.findByIds(List.of(9L, 3L, 5L))).thenReturn(posts);
        when(counts.of(any(), any())).thenReturn(1000L);
        var found = pages.page(board, page);
        assertThat(found.getContent()).extracting(ArticleSummary::getId).containsExactly(9L, 3L, 5L);
        assertThat(found.getTotalElements()).isEqualTo(1000L);
        verify(summaries, never()).findByBoardAndNoticeFalse(any(), any());
    }

    private static ArticleSummary post(Long id) {
        var post = mock(ArticleSummary.class);
        when(post.getId()).thenReturn(id);
        return post;
    }
}
