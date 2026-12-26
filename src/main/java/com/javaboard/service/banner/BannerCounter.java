package com.javaboard.service.banner;

import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.banner.BannerPlace;
import com.javaboard.service.system.DailyCounter;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Counts banner impressions and clicks in memory ({@link DailyCounter}) and writes them to {@code banner_daily_stats}
 * every {@link BannerSettings#flushSeconds()} seconds and when the server stops. Each
 * counts once a day per browser in each place ({@link BannerPlace}): this server remembers the day's marks it counted (service/visitor/DailyMark), so
 * reporting again counts nothing, people sharing an IP address count apart, and nothing is kept about them.
 */
@Component
public class BannerCounter implements MemoryQueue {

    private static final int IMPRESSIONS = 0;
    private static final int CLICKS = 1;

    private final DailyCounter<BannerPlace> counts;

    public BannerCounter(BannerStatsWriter writer, BannerSettings settings, StorageTimeZone storageTimeZone,
                         @Value("${javaboard.banner.scheduled-flush:true}") boolean scheduled) {
        this.counts = new DailyCounter<>("banner", 2,
                (place, day, counted) -> writer.add(place, day, counted[IMPRESSIONS], counted[CLICKS]),
                storageTimeZone, settings::flushSeconds, scheduled);
    }

    void impression(BannerPlace place, String mark) {
        counts.countOnce(place, IMPRESSIONS, mark);
    }

    void click(BannerPlace place, String mark) {
        counts.countOnce(place, CLICKS, mark);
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
