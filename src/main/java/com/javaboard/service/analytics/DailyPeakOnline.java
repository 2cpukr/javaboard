package com.javaboard.service.analytics;

import com.javaboard.domain.analytics.DailyVisitStat;
import com.javaboard.repository.analytics.DailyVisitStatRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The day's most current visitors at once ("최대 동시접속", user decision 2026-12-20): every minute the current visitors
 * count (already kept by {@link CurrentVisitors}, read from memory) is compared with the day's peak this server knows,
 * and only a higher one is written ({@code daily_visit_stats.peak_online}, only where the row's is lower, so servers
 * sharing the presence store agree). Days are dates of the storage time zone, like the daily visitors.
 */
@Service
public class DailyPeakOnline {

    private static final Logger log = LoggerFactory.getLogger(DailyPeakOnline.class);

    private final CurrentVisitors visitors;
    private final DailyVisitors days;
    private final DailyVisitStatRepository stats;
    private final NewTransaction transaction;
    private final UpdateOrInsert updateOrInsert;
    private volatile Peak known = new Peak(LocalDate.MIN, 0);

    private record Peak(LocalDate day, long online) {
    }

    public DailyPeakOnline(CurrentVisitors visitors, DailyVisitors days, DailyVisitStatRepository stats,
                           NewTransaction transaction, UpdateOrInsert updateOrInsert) {
        this.visitors = visitors;
        this.days = days;
        this.stats = stats;
        this.transaction = transaction;
        this.updateOrInsert = updateOrInsert;
    }

    @JobLabel("최대 동시접속 기록")
    @Scheduled(fixedDelayString = "${javaboard.presence.peak-interval:60s}",
            initialDelayString = "${javaboard.presence.peak-interval:60s}")
    public void record() {
        var day = days.today();
        var online = visitors.current();
        var peak = known;
        if (online <= 0 || (peak.day().equals(day) && online <= peak.online())) {
            return;
        }
        var now = Instant.now();
        try {
            Integer raised = transaction.get(() -> stats.raisePeak(day, online, now));
            if ((raised == null || raised == 0) && !stats.existsById(day)) {
                updateOrInsert.apply(() -> stats.raisePeak(day, online, now), () -> DailyVisitStat.withPeak(day, online, now));
            }
            known = new Peak(day, online);
        } catch (RuntimeException e) {
            log.warn("Could not record the day's peak of current visitors: {}", e.toString());
        }
    }
}
