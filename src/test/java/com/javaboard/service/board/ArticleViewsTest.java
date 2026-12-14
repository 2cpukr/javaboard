package com.javaboard.service.board;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.common.NewTransaction;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** View counts wait in memory and are written in one update per post (no write per page). */
class ArticleViewsTest {

    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    @Test
    @SuppressWarnings("unchecked")
    void countsEachReaderOnceAndWritesTheViewsOfAPostInOneUpdate() {
        var transaction = mock(NewTransaction.class);
        when(transaction.get(any(Supplier.class))).thenAnswer(call -> ((Supplier<?>) call.getArgument(0)).get());
        when(articles.addViews(anyLong(), anyInt())).thenReturn(1);
        var views = new ArticleViews(articles, transaction, events, new StorageTimeZone("Asia/Seoul"), 10);

        views.count("reader-1", 7L);
        views.count("reader-1", 7L);
        views.count("reader-2", 7L);
        views.count("reader-1", 8L);
        assertThat(views.pending(7L)).isEqualTo(2);
        verify(articles, never()).addViews(anyLong(), anyInt());

        views.flush();
        verify(articles).addViews(7L, 2);
        verify(articles).addViews(8L, 1);
        verify(events).publishEvent(new ArticleCountedEvent(7L));
        assertThat(views.pending(7L)).isZero();
    }
}
