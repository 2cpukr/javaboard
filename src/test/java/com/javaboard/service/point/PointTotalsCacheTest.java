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

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The admin point screen counts everyone's entries once in a while, not on every page; a member's are always current. */
class PointTotalsCacheTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 5);
    private static final PointFilter EVERYONE = new PointFilter("", null, null, null, null, null, null);
    private static final PointFilter ONE_BOARD = new PointFilter("", null, null, null, 3L, null, null);
    private static final PointFilter ONE_DAY = new PointFilter("", null, null, null, null, DAY, DAY);
    private static final PointFilter MEMBER = new PointFilter("hong", null, 7L, 10L, null, null, null);

    private final PointHistoryRepository histories = mock(PointHistoryRepository.class);
    private final AdminListSettings listSettings = mock(AdminListSettings.class);
    private final DisplayTime displayTime = mock(DisplayTime.class);

    @BeforeEach
    void pages() {
        when(listSettings.pageSize()).thenReturn(20);
        when(displayTime.startOf(any())).thenAnswer(day -> day.<LocalDate>getArgument(0).atStartOfDay(ZoneOffset.UTC).toInstant());
        when(histories.findNewest(any(), any(), any(), any(), any())).thenReturn(List.of());
        when(histories.countEntries(any(), any(), any(), any())).thenReturn(45L);
        when(histories.countEntries(any(), eq(3L), any(), any())).thenReturn(2L);
        when(histories.totals(eq(7L), any(), any(), any())).thenReturn(List.<Object[]>of(new Object[] {5L, 0L, 1L}));
    }

    private PointQueryService service() {
        return new PointQueryService(histories, mock(UserRepository.class), mock(MemberLookup.class), mock(BoardDirectory.class),
                mock(MemberDisplayNames.class), displayTime, listSettings, Duration.ofSeconds(30));
    }

    @Test
    void everyonesEntriesAreCountedOnceForAWhileAndNeverAddedUp() {
        var service = service();
        for (int page = 1; page <= 3; page++) {
            assertThat(service.totals(EVERYONE)).as("nothing to add up").isNull();
            assertThat(service.adminPage(EVERYONE, service.entries(EVERYONE), page).getTotalPages()).isEqualTo(3);
            assertThat(service.entries(ONE_BOARD)).as("a board has its own").isEqualTo(2);
            service.entries(ONE_DAY);
        }
        verify(histories, times(2)).countEntries(eq(null), eq(null), any(), any()); // all, and the one day
        verify(histories, times(1)).countEntries(null, null, Instant.parse("2026-12-05T00:00:00Z"), Instant.parse("2026-12-06T00:00:00Z"));
        verify(histories, times(1)).countEntries(eq(null), eq(3L), any(), any());
        verify(histories, never()).totals(any(), any(), any(), any());
    }

    @Test
    void aMembersTotalsAreAlwaysCurrent() {
        var service = service();
        service.totals(MEMBER);
        assertThat(service.totals(MEMBER).given()).isEqualTo(5);
        verify(histories, times(2)).totals(eq(7L), any(), any(), any());
    }
}
