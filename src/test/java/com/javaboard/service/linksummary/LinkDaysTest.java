package com.javaboard.service.linksummary;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class LinkDaysTest {

    @Test
    void aDayIsNamedByHowLongAgoItWas() {
        var today = LocalDate.of(2027, 1, 1);
        assertThat(LinkDays.name(today, today)).isEqualTo("오늘");
        assertThat(LinkDays.name(today.minusDays(1), today)).isEqualTo("어제");
        assertThat(LinkDays.name(LocalDate.of(2026, 12, 30), today)).isEqualTo("12월 30일");
        assertThat(LinkDays.name(LocalDate.of(2026, 1, 1), today)).as("could be this year's").isEqualTo("2026년 1월 1일");
    }
}
