package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.AppDailyTraffic;
import com.javaboard.dto.analytics.AppTrafficView;
import com.javaboard.dto.analytics.AppTrafficView.Row;
import com.javaboard.repository.analytics.AppDailyTrafficRepository;
import com.javaboard.service.common.ByteSizes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Reads the app's traffic for the admin screen; days without requests show as 0. What {@link AppTrafficCounter} still
 * keeps in memory (written every minute) is not shown yet.
 */
@Service
public class AppTrafficQueryService {

    private final AppDailyTrafficRepository traffic;
    private final StorageTimeZone storageTimeZone;

    public AppTrafficQueryService(AppDailyTrafficRepository traffic, StorageTimeZone storageTimeZone) {
        this.traffic = traffic;
        this.storageTimeZone = storageTimeZone;
    }

    @Transactional(readOnly = true)
    public AppTrafficView traffic(LocalDate from, LocalDate to) {
        var period = AppStatsParts.period(from, to, LocalDate.now(storageTimeZone.zone()));
        var rows = traffic.findByStatDateBetween(period.from(), period.to());
        var byDay = rows.stream().collect(Collectors.groupingBy(AppDailyTraffic::getStatDate));
        var days = period.from().datesUntil(period.to().plusDays(1))
                .map(day -> row(day.toString(), byDay.getOrDefault(day, List.of()))).toList();
        var mostBytes = days.stream().mapToLong(day -> day.bytes().total()).max().orElse(0);
        return new AppTrafficView(period, days, row("합계", rows),
                AppStatsParts.chart(days, Row::label, Row::requests, 1, "%,d"::formatted),
                AppStatsParts.chart(days, Row::label, Row::bytes, unit(mostBytes), ByteSizes::format));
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
        return new Row(label, AppStatsParts.split(rows, AppDailyTraffic::getPlatform, AppDailyTraffic::getRequestCount),
                AppStatsParts.split(rows, AppDailyTraffic::getPlatform, AppDailyTraffic::getSentBytes));
    }
}
