package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.AppDailyScreen;
import com.javaboard.domain.analytics.AppVisitLog;
import com.javaboard.repository.analytics.AppDailyScreenRepository;
import com.javaboard.repository.analytics.AppVisitLogRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.presence.AppScreen;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.service.visitor.SeenToday;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;

/**
 * Counts who used the app of each platform on a day (storage time zone) and which screens they opened. A person's first
 * request of the day writes one {@code app_visit_logs} row, so they count once whatever server they come to; the
 * numbers themselves are added up in memory and written with the app's traffic, every
 * {@code javaboard.app-traffic.flush-interval} and when the server stops. Which screens someone opened is not kept.
 */
@Component
public class AppUseCounter implements MemoryQueue {

    /** Beyond this many visitors a day, this server stops remembering them and lets the database tell. */
    private static final int MAX_REMEMBERED = 200_000;
    private static final Logger log = LoggerFactory.getLogger(AppUseCounter.class);

    private record Key(LocalDate day, AppPlatform platform, AppScreen screen) {
    }

    private final AppTrafficCounter traffic;
    private final AppDailyScreenRepository screens;
    private final AppVisitLogRepository visits;
    private final NewTransaction transaction;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final boolean scheduled;
    private final SeenToday counted = new SeenToday(MAX_REMEMBERED);
    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<Key, Long> pending = new PendingCounts<>("app screens", Integer.MAX_VALUE,
            PendingCounts.AfterFailure.STOP, Long::sum, activity, this::write);

    public AppUseCounter(AppTrafficCounter traffic, AppDailyScreenRepository screens, AppVisitLogRepository visits,
                         NewTransaction transaction, UpdateOrInsert updateOrInsert, StorageTimeZone storageTimeZone,
                         @Value("${javaboard.app-traffic.scheduled-flush:true}") boolean scheduled) {
        this.traffic = traffic;
        this.screens = screens;
        this.visits = visits;
        this.transaction = transaction;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.scheduled = scheduled;
    }

    private LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    /** Counts the screen this request of the app opens, if it does. */
    void view(HttpServletRequest request, AppPlatform platform) {
        var screen = AppScreen.viewed(request);
        if (screen != null) {
            pending.add(new Key(today(), platform, screen), 1L);
        }
    }

    /** Counts the visitor once a day for each platform they use. A database error never breaks the request. */
    void visitor(VisitorIdentity visitor, AppPlatform platform) {
        var today = today();
        var key = platform.id() + ":" + visitor.key();
        if (!counted.take(today, key)) {
            return;
        }
        try {
            transaction.run(() -> visits.saveAndFlush(new AppVisitLog(today, platform.id(), visitor.key())));
            traffic.countVisitor(today, platform);
        } catch (DataIntegrityViolationException alreadyCounted) {
            log.debug("An app visitor was counted before this server started");
        } catch (RuntimeException e) {
            counted.forget(today, key);
            activity.failed(e);
            log.warn("Could not count an app visitor: {}", e.toString());
        }
    }

    @JobLabel("앱에서 본 화면 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.app-traffic.flush-interval:60s}",
            initialDelayString = "${javaboard.app-traffic.flush-interval:60s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Writes what was counted so far; kept for the next time when that fails. */
    @PreDestroy
    public void flush() {
        pending.flush();
    }

    @Override
    public QueueStatus queueStatus() {
        return activity.status("앱에서 본 화면", pending.size());
    }

    private long write(Map<Key, Long> batch) {
        updateOrInsert.applyAll(batch.entrySet(),
                row -> screens.add(row.getKey().day(), row.getKey().platform().id(), row.getKey().screen().name(), row.getValue()),
                row -> new AppDailyScreen(row.getKey().day(), row.getKey().platform().id(), row.getKey().screen().name(),
                        row.getValue()));
        return batch.size();
    }

    /** The keys only tell who was counted on their day; yesterday's stay for a server whose day is not over. */
    @JobLabel("지난 앱 방문자 기록 지우기")
    @Scheduled(fixedDelayString = "${javaboard.visit.cleanup-interval:6h}")
    public void removeOldVisits() {
        transaction.run(() -> visits.deleteBefore(today().minusDays(1)));
    }
}
