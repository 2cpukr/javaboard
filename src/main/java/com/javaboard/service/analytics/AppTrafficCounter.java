package com.javaboard.service.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.AppDailyTraffic;
import com.javaboard.repository.analytics.AppDailyTrafficRepository;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.service.visitor.AppPlatform;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;

/**
 * Counts the member app's requests and the bytes sent for them per platform and day (storage time zone) in memory and
 * adds them to {@code app_daily_traffic} every {@code javaboard.app-traffic.flush-interval} and when the server stops,
 * so a request costs no database write. No member, address or path is kept.
 */
@Component
public class AppTrafficCounter implements MemoryQueue {

    private record Key(LocalDate day, AppPlatform platform) {
    }

    private record Traffic(long requests, long bytes, long visitors) {
        Traffic plus(Traffic other) {
            return new Traffic(requests + other.requests, bytes + other.bytes, visitors + other.visitors);
        }
    }

    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<Key, Traffic> pending;
    private final AppDailyTrafficRepository traffic;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final boolean scheduled;

    public AppTrafficCounter(AppDailyTrafficRepository traffic, UpdateOrInsert updateOrInsert, StorageTimeZone storageTimeZone,
                             @Value("${javaboard.app-traffic.scheduled-flush:true}") boolean scheduled) {
        this.traffic = traffic;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.scheduled = scheduled;
        this.pending = new PendingCounts<>("app traffic", Integer.MAX_VALUE, PendingCounts.AfterFailure.STOP, Traffic::plus,
                activity, this::write);
    }

    /** Counts one answered request of the app and the size of its answer. */
    public void count(AppPlatform platform, long bytes) {
        pending.add(new Key(LocalDate.now(storageTimeZone.zone()), platform), new Traffic(1, Math.max(0, bytes), 0));
    }

    /** Counts someone who uses the platform's app for the first time that day ({@link AppUseCounter} tells who does). */
    void countVisitor(LocalDate day, AppPlatform platform) {
        pending.add(new Key(day, platform), new Traffic(0, 0, 1));
    }

    @JobLabel("앱 트래픽 쓰기")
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
        return activity.status("앱 트래픽", pending.size());
    }

    private long write(Map<Key, Traffic> batch) {
        updateOrInsert.applyAll(batch.entrySet(),
                row -> traffic.add(row.getKey().day(), row.getKey().platform().id(), row.getValue().requests(),
                        row.getValue().bytes(), row.getValue().visitors()),
                row -> new AppDailyTraffic(row.getKey().day(), row.getKey().platform().id(), row.getValue().requests(),
                        row.getValue().bytes(), row.getValue().visitors()));
        return batch.size();
    }
}
