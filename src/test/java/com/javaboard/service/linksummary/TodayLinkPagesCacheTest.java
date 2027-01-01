package com.javaboard.service.linksummary;

import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.link.ListedLinks;
import com.javaboard.repository.link.ListedLinks.Wanted;
import com.javaboard.service.board.ArticleQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The boxes stand on nearly every page: what they show is read once, and again only after a change or on a new day. */
class TodayLinkPagesCacheTest {

    private static final Wanted ALL = Wanted.all(List.of(1L, 2L), false, List.of());

    private final ListedLinks links = mock(ListedLinks.class);
    private final LinkDays days = mock(LinkDays.class);
    private TodayLinkPages pages;

    @BeforeEach
    void kept() {
        var transaction = mock(TransactionTemplate.class);
        when(transaction.execute(any())).thenAnswer(call -> call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        when(links.find(any(), anyInt(), anyInt())).thenReturn(List.of());
        when(days.today()).thenReturn(LocalDate.of(2027, 1, 1));
        pages = new TodayLinkPages(links, mock(ArticleSummaryRepository.class), mock(ArticleQueryService.class), days, transaction, Duration.ofMinutes(1));
    }

    private void shown(Wanted wanted) {
        pages.items(wanted, 0, 3);
    }

    @Test
    void theSameLinksAreReadOnceForAll() {
        for (int visitor = 0; visitor < 5; visitor++) {
            shown(Wanted.all(List.of(1L, 2L), false, List.of()));
        }
        verify(links, times(1)).find(any(), anyInt(), anyInt());
        shown(Wanted.all(List.of(1L), false, List.of()));
        verify(links, times(2)).find(any(), anyInt(), anyInt());
    }

    @Test
    void aChangeAndANewDayReadThemAgain() {
        shown(ALL);
        pages.onChange(new ListedLinksChangedEvent());
        shown(ALL);
        shown(ALL);
        verify(links, times(2)).find(any(), anyInt(), anyInt());
        when(days.today()).thenReturn(LocalDate.of(2027, 1, 2));
        shown(ALL);
        verify(links, times(3)).find(any(), anyInt(), anyInt());
    }
}
