package com.javaboard.service.analytics;

import com.javaboard.dto.analytics.AppSplit;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.StackedChart;
import com.javaboard.service.visitor.AppPlatform;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

/** What the two views of the app statistics screen (use, traffic) make alike: the period, the split, the drawing. */
final class AppStatsParts {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;
    /** About this many days have their label below a drawing. */
    private static final int LABELS = 6;

    private AppStatsParts() {
    }

    /** The period asked for, as {@link DateRange#of} (the last {@value #DEFAULT_DAYS} days unless given), up to today. */
    static DateRange period(LocalDate from, LocalDate to, LocalDate today) {
        return DateRange.of(notAfter(today, from), notAfter(today, to), today, DEFAULT_DAYS, MAX_DAYS);
    }

    private static LocalDate notAfter(LocalDate today, LocalDate day) {
        return day != null && day.isAfter(today) ? today : day;
    }

    static <T> AppSplit split(Collection<T> rows, Function<T, String> platform, ToLongFunction<T> number) {
        return new AppSplit(sum(rows, AppPlatform.ANDROID, platform, number), sum(rows, AppPlatform.IOS, platform, number));
    }

    private static <T> long sum(Collection<T> rows, AppPlatform of, Function<T, String> platform, ToLongFunction<T> number) {
        return rows.stream().filter(row -> platform.apply(row).equals(of.id())).mapToLong(number).sum();
    }

    /** A bar per row, whose label is its day ({@code yyyy-MM-dd}). */
    static <R> StackedChart chart(List<R> rows, Function<R, String> label, Function<R, AppSplit> number, long unit,
                                  LongFunction<String> text) {
        var days = rows.stream().map(row -> {
            var split = number.apply(row);
            var day = label.apply(row);
            return new StackedChart.Day(day.substring(5), "%s 안드로이드 %s, 아이폰 %s".formatted(day,
                    text.apply(split.android()), text.apply(split.ios())), split.total(), split.ios());
        }).toList();
        return StackedChart.of(days, unit, text, Math.ceilDiv(days.size(), LABELS));
    }
}
