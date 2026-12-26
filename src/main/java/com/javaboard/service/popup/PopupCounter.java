package com.javaboard.service.popup;

import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.system.DailyCounter;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Counts popup impressions, link clicks and "다시 보지 않기" presses in memory ({@link DailyCounter}) and writes them to
 * {@code popup_daily_stats} every {@code javaboard.popup.stats-flush-seconds} (default 60) and when the server stops.
 * Each counts once a day per browser: this server remembers the day's marks it counted (service/visitor/DailyMark), so
 * reporting again counts nothing, people sharing an IP address count apart, and nothing is kept about them.
 */
@Component
public class PopupCounter implements MemoryQueue {

    private static final int IMPRESSIONS = 0;
    private static final int CLICKS = 1;
    private static final int HIDES = 2;

    private final DailyCounter<Long> counts;
    private final int flushSeconds;

    public PopupCounter(PopupStatsWriter writer, StorageTimeZone storageTimeZone,
                        @Value("${javaboard.popup.stats-flush-seconds:60}") int flushSeconds,
                        @Value("${javaboard.popup.scheduled-flush:true}") boolean scheduled) {
        this.flushSeconds = flushSeconds;
        this.counts = new DailyCounter<>("popup", 3,
                (id, day, counted) -> writer.add(id, day, counted[IMPRESSIONS], counted[CLICKS], counted[HIDES]),
                storageTimeZone, () -> flushSeconds, scheduled);
    }

    /** How late the statistics may be. */
    public int flushSeconds() {
        return flushSeconds;
    }

    void impression(Long popupId, String mark) {
        counts.countOnce(popupId, IMPRESSIONS, mark);
    }

    void click(Long popupId, String mark) {
        counts.countOnce(popupId, CLICKS, mark);
    }

    void hide(Long popupId, String mark) {
        counts.countOnce(popupId, HIDES, mark);
    }

    /** Runs every second and writes the counts once the interval has passed. */
    @JobLabel("팝업 통계 쓰기")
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
        return counts.status("팝업 노출·클릭·닫기");
    }
}
