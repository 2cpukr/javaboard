package com.javaboard.service.board;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.common.NewTransaction;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** View counts wait in memory and are written in one update per post (no write per page). */
class ArticleViewsTest {

    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final NewTransaction transaction = mock(NewTransaction.class);

    @Test
    @SuppressWarnings("unchecked")
    void countsEachReaderOnceAndWritesTheViewsOfAPostInOneUpdate() {
        when(transaction.get(any(Supplier.class))).thenAnswer(call -> ((Supplier<?>) call.getArgument(0)).get());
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

    private ArticleViews views() {
        return new ArticleViews(articles, transaction, events, new StorageTimeZone("Asia/Seoul"), 10);
    }

    private static ArticleHead post(Long id, Long authorId) {
        var post = mock(ArticleHead.class, CALLS_REAL_METHODS);
        doReturn(id).when(post).getId();
        doReturn(authorId).when(post).getAuthorId();
        return post;
    }
}
