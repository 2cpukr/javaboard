package com.javaboard.service.analytics;

import com.javaboard.domain.analytics.DailyVisitStat;
import com.javaboard.dto.common.StatsMonth;
import com.javaboard.dto.analytics.VisitStatsView;
import com.javaboard.repository.analytics.DailyVisitStatRepository;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reads the daily visitor totals for the admin screen; days without visitors show as 0. */
@Service
public class VisitStatsQueryService {

    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM-dd");

    private final DailyVisitStatRepository stats;
    private final DailyVisitors dailyVisitors;
    private final DisplayTime displayTime;

    public VisitStatsQueryService(DailyVisitStatRepository stats, DailyVisitors dailyVisitors, DisplayTime displayTime) {
        this.stats = stats;
        this.dailyVisitors = dailyVisitors;
        this.displayTime = displayTime;
    }

    /** The statistics with the days of {@code month} ({@code yyyy-MM}; this month when missing, unreadable or in the future). */
    @Transactional(readOnly = true)
    public VisitStatsView stats(String month) {
        var today = dailyVisitors.today();
        var shown = StatsMonth.of(month, today);
        var current = YearMonth.from(today);

        var yearRows = byDate(stats.findByStatDateBetweenOrderByStatDateAsc(shown.yearStart(), shown.yearEnd()));
        var days = shown.days().stream().map(day -> {
            var stat = yearRows.get(day);
            return new VisitStatsView.Row(day.toString(), visitors(stat), members(stat), peak(stat, displayTime::formatTime));
        }).toList();
        var months = shown.yearMonths().stream().map(ym -> {
            var inMonth = yearRows.values().stream().filter(stat -> YearMonth.from(stat.getStatDate()).equals(ym)).toList();
            return new VisitStatsView.Row(ym.toString(), inMonth.stream().mapToLong(VisitStatsQueryService::visitors).sum(),
                    inMonth.stream().mapToLong(VisitStatsQueryService::members).sum(), highest(inMonth, this::dayOf));
        }).toList();
        var inShownMonth = shown.days().stream().map(yearRows::get).filter(Objects::nonNull).toList();

        // Today and yesterday in one query (also when the chosen month is another).
        var recent = byDate(stats.findByStatDateBetweenOrderByStatDateAsc(today.minusDays(1), today));
        var todayRow = recent.get(today);
        var yesterdayRow = recent.get(today.minusDays(1));
        var busiest = stats.findFirstByOrderByUniqueVisitorsDescStatDateDesc();
        return new VisitStatsView(visitors(todayRow), visitors(yesterdayRow),
                stats.sumBetween(current.atDay(1), today), stats.sumAll(),
                busiest != null ? busiest.getStatDate() : null, busiest != null ? busiest.getUniqueVisitors() : 0,
                shown.month(), shown.previous(), shown.next(),
                days, sum(days), max(days), months, sum(months), max(months), dailyVisitors.shownInSidebar(),
                peak(todayRow, displayTime::formatTime), peak(yesterdayRow, displayTime::formatTime),
                highest(inShownMonth, stat -> dayOf(stat) + " " + displayTime.formatTime(stat.getPeakOnlineAt())),
                highest(yearRows.values(), this::dayOf));
    }

    /** The last {@code count} days, today last. */
    @Transactional(readOnly = true)
    public List<VisitStatsView.Row> lastDays(int count) {
        var today = dailyVisitors.today();
        var first = today.minusDays(count - 1L);
        var rows = byDate(stats.findByStatDateBetweenOrderByStatDateAsc(first, today));
        return first.datesUntil(today.plusDays(1)).map(day -> {
            var stat = rows.get(day);
            return new VisitStatsView.Row(day.equals(today) ? "오늘" : MONTH_DAY.format(day), visitors(stat), members(stat),
                    peak(stat, displayTime::formatTime));
        }).toList();
    }

    private static Map<LocalDate, DailyVisitStat> byDate(List<DailyVisitStat> rows) {
        return rows.stream().collect(Collectors.toMap(DailyVisitStat::getStatDate, Function.identity()));
    }

    /** The day's peak, its time written by {@code at}. */
    private static VisitStatsView.Peak peak(DailyVisitStat stat, Function<Instant, String> at) {
        if (stat == null || stat.getPeakOnline() == null || stat.getPeakOnline() <= 0) {
            return VisitStatsView.Peak.NONE;
        }
        return new VisitStatsView.Peak(stat.getPeakOnline(), at.apply(stat.getPeakOnlineAt()));
    }

    /** The highest peak of the days (the earliest day when equal), with {@code at} of that day. */
    private static VisitStatsView.Peak highest(Collection<DailyVisitStat> days, Function<DailyVisitStat, String> at) {
        return days.stream()
                .filter(stat -> stat.getPeakOnline() != null && stat.getPeakOnline() > 0)
                .min(Comparator.comparing(DailyVisitStat::getPeakOnline).reversed().thenComparing(DailyVisitStat::getStatDate))
                .map(stat -> new VisitStatsView.Peak(stat.getPeakOnline(), at.apply(stat)))
                .orElse(VisitStatsView.Peak.NONE);
    }

    private String dayOf(DailyVisitStat stat) {
        return MONTH_DAY.format(stat.getStatDate());
    }

    private static long visitors(DailyVisitStat stat) {
        return stat == null ? 0 : stat.getUniqueVisitors();
    }

    private static long members(DailyVisitStat stat) {
        return stat == null ? 0 : stat.getLoggedInVisitors();
    }

    private static long sum(List<VisitStatsView.Row> rows) {
        return rows.stream().mapToLong(VisitStatsView.Row::visitors).sum();
    }

    private static long max(List<VisitStatsView.Row> rows) {
        return rows.stream().mapToLong(VisitStatsView.Row::visitors).max().orElse(0);
    }
}
