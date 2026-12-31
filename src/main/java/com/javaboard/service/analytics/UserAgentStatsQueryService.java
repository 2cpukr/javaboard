package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.analytics.AgentDayTotal;
import com.javaboard.dto.analytics.AgentStatsView;
import com.javaboard.dto.common.StatsMonth;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads the User-Agent statistics for the admin screen; days without requests show as 0. Counts still in memory
 * ({@link UserAgentCounter}, written every minute) are not shown yet. Months that are over come from memory
 * ({@link UserAgentMonths}).
 */
@Service
public class UserAgentStatsQueryService {

    private final UserAgentDailyStatRepository stats;
    private final UserAgentMonths monthly;
    private final StorageTimeZone storageTimeZone;

    public UserAgentStatsQueryService(UserAgentDailyStatRepository stats, UserAgentMonths monthly,
                                      StorageTimeZone storageTimeZone) {
        this.stats = stats;
        this.monthly = monthly;
        this.storageTimeZone = storageTimeZone;
    }

    /** {@code month} as {@code yyyy-MM} (this month when missing, unreadable or in the future). */
    @Transactional(readOnly = true)
    public AgentStatsView stats(String month) {
        var shown = StatsMonth.of(month, LocalDate.now(storageTimeZone.zone()));
        var year = new LinkedHashMap<YearMonth, UserAgentMonths.Month>();
        shown.yearMonths().forEach(ym -> year.put(ym, monthly.of(ym, shown.today())));
        var chosenMonth = year.get(shown.month());
        var dayRows = chosenMonth.days().stream().collect(Collectors.toMap(AgentDayTotal::day, Function.identity()));
        var days = shown.days().stream().map(date -> dayRow(date, dayRows.get(date))).toList();
        var months = year.entrySet().stream().map(entry -> monthRow(entry.getKey(), entry.getValue())).toList();
        return new AgentStatsView(shown, days, total(shown.month().toString(), days, chosenMonth.agents()), max(days),
                months, max(months), total(String.valueOf(shown.month().getYear()), months,
                stats.countAgents(shown.yearStart(), shown.yearEnd())));
    }

    private static AgentStatsView.Row dayRow(LocalDate date, AgentDayTotal total) {
        return total == null ? new AgentStatsView.Row(date.toString(), 0, 0, 0)
                : new AgentStatsView.Row(date.toString(), total.requests(), total.blocked(), total.agents());
    }

    private static AgentStatsView.Row monthRow(YearMonth month, UserAgentMonths.Month found) {
        return new AgentStatsView.Row(month.toString(), found.days().stream().mapToLong(AgentDayTotal::requests).sum(),
                found.days().stream().mapToLong(AgentDayTotal::blocked).sum(), found.agents());
    }

    private static AgentStatsView.Row total(String label, List<AgentStatsView.Row> rows, long agents) {
        return new AgentStatsView.Row(label, rows.stream().mapToLong(AgentStatsView.Row::requests).sum(),
                rows.stream().mapToLong(AgentStatsView.Row::blocked).sum(), agents);
    }

    private static long max(List<AgentStatsView.Row> rows) {
        return rows.stream().mapToLong(AgentStatsView.Row::requests).max().orElse(0);
    }
}
