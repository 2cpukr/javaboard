package com.javaboard.service.analytics;

import com.javaboard.dto.analytics.AgentDayTotal;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import com.javaboard.service.common.RecentCache;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * A month of the User-Agent statistics: its days and how many different User-Agents it had. A month that is over no
 * longer changes, so it is counted once and kept in memory; this month is counted each time. The day after a month
 * ends still counts as part of it, because the last minute's requests are written late ({@link UserAgentCounter}).
 */
@Component
public class UserAgentMonths {

    /** Months kept: more than the years an administrator turns through. */
    static final int KEPT = 60;
    /** Read again at least this often, as days past the retention period are deleted from the oldest months. */
    static final Duration KEPT_FOR = Duration.ofHours(24);

    /** @param days the days with requests, in order */
    public record Month(List<AgentDayTotal> days, long agents) {
    }

    private final UserAgentDailyStatRepository stats;
    private final RecentCache<YearMonth, Month> finished = new RecentCache<>(KEPT, KEPT_FOR);

    public UserAgentMonths(UserAgentDailyStatRepository stats) {
        this.stats = stats;
    }

    @Transactional(readOnly = true)
    public Month of(YearMonth month, LocalDate today) {
        if (!month.atEndOfMonth().isBefore(today.minusDays(1))) {
            return read(month);
        }
        return finished.get(month).orElseGet(() -> {
            var read = read(month);
            finished.put(month, read);
            return read;
        });
    }

    private Month read(YearMonth month) {
        var days = stats.dailyTotals(month.atDay(1), month.atEndOfMonth());
        return new Month(days, days.isEmpty() ? 0 : stats.countAgents(month.atDay(1), month.atEndOfMonth()));
    }
}
