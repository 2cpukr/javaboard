package com.javaboard.dto.common;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** A period of whole days for statistics screens, both ends included. */
public record DateRange(LocalDate from, LocalDate to) {

    /**
     * The period asked for: a missing {@code to} is {@code today}, a missing {@code from} makes it the last
     * {@code defaultDays} days, swapped ends are put in order, and a period longer than {@code maxDays} keeps its last
     * {@code maxDays} days.
     */
    public static DateRange of(LocalDate from, LocalDate to, LocalDate today, int defaultDays, int maxDays) {
        var end = to != null ? to : today;
        var start = from != null ? from : end.minusDays(defaultDays - 1);
        if (start.isAfter(end)) {
            var swap = start;
            start = end;
            end = swap;
        }
        if (ChronoUnit.DAYS.between(start, end) >= maxDays) {
            start = end.minusDays(maxDays - 1);
        }
        return new DateRange(start, end);
    }

    /**
     * The period asked for of records kept since {@code oldest}, however long: a missing {@code to} is {@code today}, a
     * missing {@code from} makes it the last {@code defaultDays} days, swapped ends are put in order, and days before
     * {@code oldest} or after {@code today}, which have no records, are left out.
     */
    public static DateRange within(LocalDate oldest, LocalDate today, LocalDate from, LocalDate to, int defaultDays) {
        var end = clamp(to != null ? to : today, oldest, today);
        var start = clamp(from != null ? from : end.minusDays(defaultDays - 1), oldest, today);
        return start.isAfter(end) ? new DateRange(end, start) : new DateRange(start, end);
    }

    private static LocalDate clamp(LocalDate day, LocalDate oldest, LocalDate today) {
        return day.isBefore(oldest) ? oldest : day.isAfter(today) ? today : day;
    }
}
