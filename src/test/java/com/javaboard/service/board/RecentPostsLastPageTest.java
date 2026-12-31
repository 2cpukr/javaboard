package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.traffic.BusyTimes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** How many pages 최근 게시글 has for so many posts, and which page is shown past the end. */
class RecentPostsLastPageTest {

    @ParameterizedTest
    @CsvSource({"0, 0, 1", "19, 0, 1", "20, 0, 1", "21, 0, 2", "999, 0, 50", "1000, 0, 50", "1001, 0, 50", "20, 1, 1", "40, 3, 2"})
    void thePagesOfSoManyPosts(int posts, int heldByTheAi, int pages) {
        var summaries = mock(ArticleSummaryRepository.class);
        when(summaries.findBoardOfPosts(anyCollection(), any())).thenAnswer(call ->
                Collections.nCopies(Math.min(posts + heldByTheAi, call.<Limit>getArgument(1).max()), 1L));
        when(summaries.countHeld(anyCollection())).thenReturn((long) heldByTheAi);
        when(summaries.findNewest(anyCollection(), any())).thenAnswer(call -> {
            var page = call.<Pageable>getArgument(1);
            return Collections.nCopies((int) Math.clamp(posts - page.getOffset(), 0, page.getPageSize()), mock(ArticleSummary.class));
        });
        var access = mock(BoardAccess.class);
        when(access.menu(null)).thenReturn(List.of(new BoardMenu(1L, "그룹", List.of(new BoardMenu.Item(1L, "b", "게시판", true)))));
        var recent = new RecentPosts(access, mock(BoardDirectory.class), summaries, mock(ArticleQueryService.class),
                mock(VisitorCache.class), new RecentPages(mock(BusyTimes.class), false),
                new BoardPostCounts(new SettingCache(mock(SiteSettingRepository.class), Duration.ZERO)), mock(GeneralPosts.class));

        assertThat(recent.page(null, 5L, 1).navigation().total()).isEqualTo(pages);
        assertThat(recent.page(null, 5L, 9999).navigation().current()).isEqualTo(pages);
    }
}
