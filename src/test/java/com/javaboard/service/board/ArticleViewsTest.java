package com.javaboard.service.board;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.restriction.SiteRestrictions;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * View counts wait in memory and are written in one update per post (no write per page), a batch of posts in one
 * transaction.
 */
class ArticleViewsTest {

    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final NewTransaction transaction = mock(NewTransaction.class);
    private final SiteRestrictions restrictions = mock(SiteRestrictions.class);

    @Test
    void countsEachReaderOnceAndWritesTheViewsOfAPostInOneUpdate() {
        doAnswer(call -> {
            ((Runnable) call.getArgument(0)).run();
            return null;
        }).when(transaction).run(any(Runnable.class));
        when(articles.addViews(anyLong(), anyInt())).thenReturn(1);
        var views = views();

        views.count("reader-1", post(7L, 99L), null);
        views.count("reader-1", post(7L, 99L), null);
        views.count("reader-2", post(7L, 99L), 5L);
        views.count("reader-1", post(8L, null), null);
        assertThat(views.pending(7L)).isEqualTo(2);
        verify(articles, never()).addViews(anyLong(), anyInt());

        views.flush();
        verify(articles).addViews(7L, 2);
        verify(articles).addViews(8L, 1);
        // One transaction and one event for the batch, not one per post.
        verify(transaction, times(1)).run(any(Runnable.class));
        verify(events).publishEvent(new ArticleCountedEvent(List.of(7L, 8L)));
        assertThat(views.pending(7L)).isZero();
    }

    @Test
    void aPostsViewsAreWrittenInItsBoardsPartitionAndABatchThatFailsIsKept() {
        when(articles.addViewsOnBoard(3L, 7L, 1)).thenReturn(1);
        var views = views();
        var board = mock(Board.class);
        when(board.getId()).thenReturn(3L);
        var post = post(7L, 99L);
        doReturn(board).when(post).getBoard();
        views.count("reader-1", post, null);

        // The transaction fails (e.g. the database is away): nothing is lost.
        doThrow(new IllegalStateException("no database")).when(transaction).run(any(Runnable.class));
        views.flush();
        assertThat(views.pending(7L)).isEqualTo(1);
        verify(events, never()).publishEvent(any());

        doAnswer(call -> {
            ((Runnable) call.getArgument(0)).run();
            return null;
        }).when(transaction).run(any(Runnable.class));
        views.flush();
        verify(articles).addViewsOnBoard(3L, 7L, 1);
        verify(articles, never()).addViews(anyLong(), anyInt());
        verify(events).publishEvent(new ArticleCountedEvent(7L));
        assertThat(views.pending(7L)).isZero();
    }

    @Test
    void theAuthorReadingTheirOwnPostIsNotCounted() {
        var views = views();

        views.count("author", post(7L, 5L), 5L);
        views.count("author", post(7L, 5L), 5L);
        assertThat(views.pending(7L)).isZero();

        views.count("someone", post(7L, 5L), 6L);
        assertThat(views.pending(7L)).isEqualTo(1);
    }

    @Test
    void nothingIsCountedWhileTheSiteIsReadOnly() {
        when(restrictions.readOnly()).thenReturn(true);
        var views = views();
        views.count("someone", post(7L, 5L), 6L);
        assertThat(views.pending(7L)).isZero();
    }

    private ArticleViews views() {
        return new ArticleViews(articles, transaction, events, new StorageTimeZone("Asia/Seoul"), restrictions, 10);
    }

    private static ArticleHead post(Long id, Long authorId) {
        var post = mock(ArticleHead.class, CALLS_REAL_METHODS);
        doReturn(id).when(post).getId();
        doReturn(authorId).when(post).getAuthorId();
        return post;
    }
}
