package com.javaboard.service.common;

import com.javaboard.dto.common.DateRange;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The days the statistics of one banner or popup open with: all it has been on the site so far. */
class ItemStatsTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    private static final DateRange NOTHING_COUNTED = new DateRange(null, null);

    /** Made on a day at noon, shown from the start of one until the start of another ("" for an open end). */
    private static ItemStats.Item item(String made, String startsAt, String endsAt) {
        return new ItemStats.Item(1L, "광고", null, null, "첫 화면 맨 위", List.of(), at(made + "T12:00"),
                startsAt.isEmpty() ? null : at(startsAt + "T00:00"), endsAt.isEmpty() ? null : at(endsAt + "T00:00"));
    }

    private static Instant at(String time) {
        return LocalDateTime.parse(time).atZone(SEOUL).toInstant();
    }

    private static DateRange days(String from, String to) {
        return new DateRange(LocalDate.parse(from), LocalDate.parse(to));
    }

    private static DateRange shown(ItemStats.Item item, DateRange counted) {
        return ItemStats.shown(item, counted, TODAY, SEOUL);
    }

    @Test
    void theyAreTheDaysOfItsPeriodSoFar() {
        assertThat(shown(item("2026-11-01", "2026-11-20", "2026-12-01"), NOTHING_COUNTED)).as("its last day, not the one after")
                .isEqualTo(days("2026-11-20", "2026-11-30"));
        assertThat(shown(item("2026-11-01", "2026-11-20", "2027-01-01"), NOTHING_COUNTED)).as("not over yet")
                .isEqualTo(days("2026-11-20", "2026-12-26"));
        assertThat(shown(item("2026-11-01", "2026-11-20", ""), NOTHING_COUNTED)).isEqualTo(days("2026-11-20", "2026-12-26"));
        assertThat(shown(item("2026-11-01", "", "2026-12-01"), NOTHING_COUNTED)).as("from the day it was made")
                .isEqualTo(days("2026-11-01", "2026-11-30"));
        assertThat(shown(item("2026-11-25", "2026-11-20", "2026-12-01"), NOTHING_COUNTED)).as("made after its period began")
                .isEqualTo(days("2026-11-25", "2026-11-30"));
    }

    @Test
    void daysWithCountsAreAmongThemThoughThePeriodWasChanged() {
        assertThat(shown(item("2026-10-01", "2026-12-10", "2026-12-21"), days("2026-11-28", "2026-12-15")))
                .isEqualTo(days("2026-11-28", "2026-12-20"));
        assertThat(shown(item("2026-10-01", "2027-01-01", ""), days("2026-10-05", "2026-10-09"))).as("booked again")
                .isEqualTo(days("2026-10-05", "2026-10-09"));
        assertThat(shown(ItemStats.Item.deleted(1L, "지운 광고", "2026-12-20", "그룹"), days("2026-12-01", "2026-12-03")))
                .isEqualTo(days("2026-12-01", "2026-12-03"));
    }

    @Test
    void oneThatHasNotBeenShownHasNone() {
        assertThat(shown(item("2026-12-01", "2026-12-27", ""), NOTHING_COUNTED)).as("it begins tomorrow").isNull();
        assertThat(shown(item("2026-12-20", "2026-11-01", "2026-12-01"), NOTHING_COUNTED)).as("over before it was made").isNull();
        assertThat(shown(ItemStats.Item.deleted(1L, "지운 광고", "2026-12-20", "그룹"), NOTHING_COUNTED)).isNull();
    }
}
