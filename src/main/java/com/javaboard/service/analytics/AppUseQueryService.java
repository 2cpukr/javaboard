package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.AppDailyTraffic;
import com.javaboard.dto.analytics.AppSplit;
import com.javaboard.dto.analytics.AppUseView;
import com.javaboard.dto.analytics.AppUseView.Row;
import com.javaboard.dto.analytics.AppUseView.Screen;
import com.javaboard.repository.analytics.AppDailyScreenRepository;
import com.javaboard.repository.analytics.AppDailyScreenRepository.DayViews;
import com.javaboard.repository.analytics.AppDailyScreenRepository.ScreenViews;
import com.javaboard.repository.analytics.AppDailyTrafficRepository;
import com.javaboard.service.presence.AppScreen;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Reads who used the app and which screens they opened for the admin screen; days without any show as 0. What is still
 * in memory (written every minute) is not shown yet.
 */
@Service
public class AppUseQueryService {

    private final AppDailyTrafficRepository traffic;
    private final AppDailyScreenRepository screens;
    private final StorageTimeZone storageTimeZone;

    public AppUseQueryService(AppDailyTrafficRepository traffic, AppDailyScreenRepository screens,
                              StorageTimeZone storageTimeZone) {
        this.traffic = traffic;
        this.screens = screens;
        this.storageTimeZone = storageTimeZone;
    }

    @Transactional(readOnly = true)
    public AppUseView use(LocalDate from, LocalDate to) {
        var period = AppStatsParts.period(from, to, LocalDate.now(storageTimeZone.zone()));
        var visitors = traffic.findByStatDateBetween(period.from(), period.to());
        var views = screens.viewsByDay(period.from(), period.to());
        var visitorsByDay = visitors.stream().collect(Collectors.groupingBy(AppDailyTraffic::getStatDate));
        var viewsByDay = views.stream().collect(Collectors.groupingBy(DayViews::day));
        var days = period.from().datesUntil(period.to().plusDays(1))
                .map(day -> row(day.toString(), visitorsByDay.getOrDefault(day, List.of()), viewsByDay.getOrDefault(day, List.of())))
                .toList();
        var total = row("합계", visitors, views);
        long counted = days.stream().dropWhile(day -> day.visitors().total() == 0).count();
        return new AppUseView(period, days, total, counted == 0 ? 0 : Math.round((double) total.visitors().total() / counted),
                screens(screens.viewsByScreen(period.from(), period.to())),
                AppStatsParts.chart(days, Row::label, Row::visitors, 1, "%,d"::formatted),
                AppStatsParts.chart(days, Row::label, Row::views, 1, "%,d"::formatted));
    }

    private static Row row(String label, List<AppDailyTraffic> visitors, List<DayViews> views) {
        return new Row(label, AppStatsParts.split(visitors, AppDailyTraffic::getPlatform, AppDailyTraffic::getVisitorCount),
                AppStatsParts.split(views, DayViews::platform, DayViews::views));
    }

    private static List<Screen> screens(List<ScreenViews> rows) {
        var byScreen = rows.stream().collect(Collectors.groupingBy(ScreenViews::screen)).entrySet().stream()
                .map(screen -> Map.entry(AppScreen.label(screen.getKey()),
                        AppStatsParts.split(screen.getValue(), ScreenViews::platform, ScreenViews::views)))
                .sorted(Comparator.comparingLong((Map.Entry<String, AppSplit> screen) -> screen.getValue().total()).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        double most = byScreen.isEmpty() ? 1 : Math.max(1, byScreen.getFirst().getValue().total());
        return byScreen.stream().map(screen -> new Screen(screen.getKey(), screen.getValue(),
                width(screen.getValue().android(), most), width(screen.getValue().ios(), most))).toList();
    }

    private static double width(long views, double most) {
        return Math.round(views * 1000 / most) / 10.0;
    }
}
