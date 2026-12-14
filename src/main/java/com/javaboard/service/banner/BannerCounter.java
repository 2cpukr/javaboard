package com.javaboard.service.banner;

import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.common.DailyCounter;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Counts banner impressions and clicks in memory ({@link DailyCounter}) and writes them to {@code banner_daily_stats}
 * every {@link BannerSettings#flushSeconds()} seconds and when the server stops. A visitor (IP) clicking the same
 * banner again on the same day is not counted again.
 */
@Component
public class BannerCounter implements MemoryQueue {

    private static final int IMPRESSIONS = 0;
    private static final int CLICKS = 1;

    private final DailyCounter counts;

    public BannerCounter(BannerStatsWriter writer, BannerSettings settings, StorageTimeZone storageTimeZone,
                         @Value("${javaboard.banner.scheduled-flush:true}") boolean scheduled) {
        this.counts = new DailyCounter("banner", 2,
                (id, day, counted) -> writer.add(id, day, counted[IMPRESSIONS], counted[CLICKS]),
                storageTimeZone, settings::flushSeconds, scheduled);
    }

    void impression(Long bannerId) {
        counts.count(bannerId, IMPRESSIONS);
    }

    /** Counts a click unless {@code visitor} already clicked this banner today; true when counted. */
    boolean click(Long bannerId, String visitor) {
        return counts.countOnce(bannerId, CLICKS, visitor);
    }

    /** Runs every second and writes the counts once the configured interval has passed. */
    @JobLabel("배너 통계 쓰기")
    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    public void tick() {
        counts.tick();
    }

    /** Writes every count kept so far. */
    @PreDestroy
    public void flush() {
        counts.flush();
    }

    @Override
    public QueueStatus queueStatus() {
        return counts.status("배너 노출·클릭");
    }
}
