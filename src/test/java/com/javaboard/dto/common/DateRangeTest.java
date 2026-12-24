package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DateRangeTest {

    private static final LocalDate OLDEST = LocalDate.of(2024, 12, 1);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);

    @Test
    void allThatIsKeptCanBeAskedForAtOnce() {
        assertThat(within(null, null)).isEqualTo(new DateRange(LocalDate.of(2026, 12, 18), TODAY));
        assertThat(within(OLDEST, TODAY)).isEqualTo(new DateRange(OLDEST, TODAY));
        assertThat(within(TODAY, OLDEST)).as("swapped").isEqualTo(new DateRange(OLDEST, TODAY));
    }

    @Test
    void daysWithoutRecordsAreLeftOut() {
        var mistyped = LocalDate.of(26, 1, 1);
        assertThat(within(mistyped, null)).isEqualTo(new DateRange(OLDEST, TODAY));
        assertThat(within(null, LocalDate.of(9999, 1, 1))).isEqualTo(new DateRange(LocalDate.of(2026, 12, 18), TODAY));
        assertThat(within(null, mistyped)).isEqualTo(new DateRange(OLDEST, OLDEST));
    }

    private static DateRange within(LocalDate from, LocalDate to) {
        return DateRange.within(OLDEST, TODAY, from, to, 7);
    }
}
