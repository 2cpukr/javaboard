package com.javaboard.service.point;

import com.javaboard.dto.point.PointFilter;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The admin point screen adds up everyone's history once in a while, not on every page; a member's is always current. */
class PointTotalsCacheTest {

    private static final PointFilter EVERYONE = new PointFilter("", null, null, null, null, null);
    private static final PointFilter ONE_BOARD = new PointFilter("", null, null, null, 3L, null);
    private static final PointFilter MEMBER = new PointFilter("hong", null, 7L, 10L, null, null);

    private final PointHistoryRepository histories = mock(PointHistoryRepository.class);
    private final AdminListSettings listSettings = mock(AdminListSettings.class);

    @BeforeEach
    void pages() {
        when(listSettings.pageSize()).thenReturn(20);
        when(histories.findNewest(any(), any())).thenReturn(List.of());
        when(histories.search(any(), any(), any())).thenReturn(Page.empty());
        when(histories.totals(null, null)).thenReturn(List.<Object[]>of(new Object[] {100L, -30L, 45L}));
        when(histories.totals(null, 3L)).thenReturn(List.<Object[]>of(new Object[] {7L, -1L, 2L}));
        when(histories.totals(7L, null)).thenReturn(List.<Object[]>of(new Object[] {5L, 0L, 1L}));
    }

    private PointQueryService service(Duration keep) {
        return new PointQueryService(histories, mock(UserRepository.class), mock(MemberLookup.class), mock(BoardDirectory.class),
                mock(MemberDisplayNames.class), mock(DisplayTime.class), listSettings, keep);
    }

    @Test
    void everyonesTotalsAndPageCountComeFromOneQueryKeptForAWhile() {
        var service = service(Duration.ofSeconds(30));
        for (int page = 1; page <= 3; page++) {
            assertThat(service.adminPage(EVERYONE, page).getTotalPages()).isEqualTo(3);
            assertThat(service.totals(EVERYONE).given()).isEqualTo(100);
            assertThat(service.totals(ONE_BOARD).given()).as("a board has its own").isEqualTo(7);
        }
        verify(histories, times(1)).totals(null, null);
        verify(histories, times(1)).totals(null, 3L);
        verify(histories, times(3)).findNewest(any(), any());
        verify(histories, never()).search(any(), any(), any());
    }

    @Test
    void aMembersTotalsAreAlwaysCurrent() {
        var service = service(Duration.ofSeconds(30));
        service.totals(MEMBER);
        assertThat(service.totals(MEMBER).given()).isEqualTo(5);
        verify(histories, times(2)).totals(7L, null);
    }
}
