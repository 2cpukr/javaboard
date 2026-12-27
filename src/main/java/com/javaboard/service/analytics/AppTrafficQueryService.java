package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.AppDailyTraffic;
import com.javaboard.dto.analytics.AppTrafficView;
import com.javaboard.dto.analytics.AppTrafficView.Row;
import com.javaboard.dto.analytics.AppTrafficView.Split;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.StackedChart;
import com.javaboard.repository.analytics.AppDailyTrafficRepository;
import com.javaboard.service.common.ByteSizes;
import com.javaboard.service.visitor.AppPlatform;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

/**
 * Reads the app's traffic for the admin screen; days without requests show as 0. What {@link AppTrafficCounter} still
 * keeps in memory (written every minute) is not shown yet.
 */
@Service
public class AppTrafficQueryService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;
    /** About this many days have their label below a drawing. */
    private static final int LABELS = 6;

    private final AppDailyTrafficRepository traffic;
    private final StorageTimeZone storageTimeZone;

    public AppTrafficQueryService(AppDailyTrafficRepository traffic, StorageTimeZone storageTimeZone) {
        this.traffic = traffic;
        this.storageTimeZone = storageTimeZone;
    }

    /** The period asked for, as {@link DateRange#of} (the last {@value #DEFAULT_DAYS} days unless given), up to today. */
    @Transactional(readOnly = true)
    public AppTrafficView traffic(LocalDate from, LocalDate to) {
        var today = LocalDate.now(storageTimeZone.zone());
        var period = DateRange.of(notAfter(today, from), notAfter(today, to), today, DEFAULT_DAYS, MAX_DAYS);
        var rows = traffic.findByStatDateBetween(period.from(), period.to());
        var byDay = rows.stream().collect(Collectors.groupingBy(AppDailyTraffic::getStatDate));
        var days = period.from().datesUntil(period.to().plusDays(1))
                .map(day -> row(day.toString(), byDay.getOrDefault(day, List.of()))).toList();
        var mostBytes = days.stream().mapToLong(day -> day.bytes().total()).max().orElse(0);
        return new AppTrafficView(period, days, row("합계", rows),
                chart(days, Row::requests, 1, "%,d"::formatted), chart(days, Row::bytes, unit(mostBytes), ByteSizes::format));
    }

    private static LocalDate notAfter(LocalDate today, LocalDate day) {
        return day != null && day.isAfter(today) ? today : day;
    }

    private static StackedChart chart(List<Row> rows, Function<Row, Split> number, long unit, LongFunction<String> text) {
        var days = rows.stream().map(row -> {
            var split = number.apply(row);
            return new StackedChart.Day(row.label().substring(5), "%s 안드로이드 %s, 아이폰 %s".formatted(row.label(),
                    text.apply(split.android()), text.apply(split.ios())), split.total(), split.ios());
        }).toList();
        return StackedChart.of(days, unit, text, Math.ceilDiv(days.size(), LABELS));
    }

    /** The largest of KB, MB, GB, TB that {@code bytes} fill, so that the scale's numbers are round in it. */
    private static long unit(long bytes) {
        long unit = 1024;
        while (bytes / unit >= 1024) {
            unit *= 1024;
        }
        return unit;
    }

    private static Row row(String label, List<AppDailyTraffic> rows) {
        return new Row(label, split(rows, AppDailyTraffic::getRequestCount), split(rows, AppDailyTraffic::getSentBytes));
    }

    private static Split split(List<AppDailyTraffic> rows, ToLongFunction<AppDailyTraffic> number) {
        return new Split(sum(rows, AppPlatform.ANDROID, number), sum(rows, AppPlatform.IOS, number));
    }

    private static long sum(List<AppDailyTraffic> rows, AppPlatform platform, ToLongFunction<AppDailyTraffic> number) {
        return rows.stream().filter(row -> row.getPlatform().equals(platform.id())).mapToLong(number).sum();
    }
}
