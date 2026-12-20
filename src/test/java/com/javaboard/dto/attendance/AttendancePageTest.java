package com.javaboard.dto.attendance;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The empty list says "오늘" only when it shows today (the calendar's today cell). */
class AttendancePageTest {

    private static AttendancePage listing(String listDate) {
        var calendar = new AttendancePage.Calendar("2026년 12월", null, null, List.of(List.of(
                new AttendancePage.Day(18, false, false, "2026-12-18"),
                new AttendancePage.Day(19, false, true, "2026-12-19"))));
        return new AttendancePage(calendar, null, true, null, null, null, null, "", listDate, true);
    }

    @Test
    void theListShowsTodayOnlyForTheTodayCell() {
        assertThat(listing("2026-12-19").listIsToday()).isTrue();
        assertThat(listing("2026-12-18").listIsToday()).isFalse();
        assertThat(listing("2025-11-01").listIsToday()).isFalse();
    }
}
