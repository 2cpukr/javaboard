package com.javaboard.domain.ranking;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/** The periods members are ranked over (회원 순위): a week from Monday, a calendar month, in the site's time zone. */
public enum RankingPeriod {
    WEEK("지난주"), MONTH("지난달");

    private final String label;

    RankingPeriod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** The first day of the last finished period, seen from {@code today}. */
    public LocalDate lastStart(LocalDate today) {
        return this == WEEK ? today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
                : today.withDayOfMonth(1).minusMonths(1);
    }

    /** The day after the period that starts on {@code start}. */
    public LocalDate end(LocalDate start) {
        return this == WEEK ? start.plusWeeks(1) : start.plusMonths(1);
    }
}
