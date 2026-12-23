package com.javaboard.service.analytics;

import com.javaboard.dto.analytics.AgentDayTotal;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A month that is over is counted once; the month that still gets requests is counted each time. */
class UserAgentMonthsTest {

    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);
    private static final LocalDate FIRST = NOVEMBER.atDay(1);
    private static final LocalDate LAST = NOVEMBER.atEndOfMonth();

    private final UserAgentDailyStatRepository stats = mock(UserAgentDailyStatRepository.class);
    private final UserAgentMonths months = new UserAgentMonths(stats);

    @Test
    void aMonthThatIsOverIsCountedOnce() {
        when(stats.dailyTotals(FIRST, LAST)).thenReturn(List.of(new AgentDayTotal(FIRST, 5, 1, 3)));
        when(stats.countAgents(FIRST, LAST)).thenReturn(3L);

        for (int i = 0; i < 3; i++) {
            assertThat(months.of(NOVEMBER, LocalDate.of(2026, 12, 23)).agents()).isEqualTo(3);
        }
        verify(stats, times(1)).dailyTotals(FIRST, LAST);
        verify(stats, times(1)).countAgents(FIRST, LAST);
    }

    @Test
    void theMonthIsCountedEachTimeUntilItsLastRequestsAreWritten() {
        when(stats.dailyTotals(FIRST, LAST)).thenReturn(List.of(new AgentDayTotal(FIRST, 5, 1, 3)));
        when(stats.countAgents(FIRST, LAST)).thenReturn(3L, 4L, 5L);

        assertThat(months.of(NOVEMBER, LAST).agents()).isEqualTo(3);
        assertThat(months.of(NOVEMBER, LAST.plusDays(1)).agents()).as("yesterday's last minute").isEqualTo(4);
        assertThat(months.of(NOVEMBER, LAST.plusDays(2)).agents()).isEqualTo(5);
        assertThat(months.of(NOVEMBER, LAST.plusDays(3)).agents()).isEqualTo(5);
    }

    @Test
    void aMonthWithoutRequestsNeedsNoCount() {
        when(stats.dailyTotals(any(), any())).thenReturn(List.of());

        assertThat(months.of(NOVEMBER, LAST).agents()).isZero();
        verify(stats, never()).countAgents(any(), any());
    }
}
