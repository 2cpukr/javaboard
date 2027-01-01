package com.javaboard.service.linksummary;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.link.LinkSummaryRepository;
import com.javaboard.service.system.DailyCounter;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueStatus;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Counts how often the links with something told of them are opened, from posts and "오늘의 링크" together (user decision
 * 2027-01-01), like the clicks of banners: once a day per browser, in memory first, one number a link. Who opened it is
 * kept nowhere. The browser reports it by itself ({@code site-ui/link-opens.js}), so the link stays the page's own address.
 */
@Component
public class LinkOpens implements MemoryQueue {

    public static final String PATH = "/go/link";
    static final int FLUSH_SECONDS = 10;

    private final DailyCounter<Long> counts;

    LinkOpens(LinkSummaryRepository links, TransactionTemplate transaction, StorageTimeZone storageTimeZone,
              @Value("${javaboard.link-opens.scheduled-flush:true}") boolean scheduled) {
        this.counts = new DailyCounter<>("link open", 1,
                (id, day, counted) -> Boolean.TRUE.equals(transaction.execute(status -> links.addOpens(id, counted[0]) > 0)),
                storageTimeZone, () -> FLUSH_SECONDS, scheduled);
    }

    /** @param mark the browser's mark of the day ({@code service/visitor/DailyMark}) */
    public void opened(Long linkId, String mark) {
        counts.countOnce(linkId, 0, mark);
    }

    @JobLabel("링크 연 횟수 쓰기")
    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    public void tick() {
        counts.tick();
    }

    @PreDestroy
    public void flush() {
        counts.flush();
    }

    @Override
    public QueueStatus queueStatus() {
        return counts.status("링크 연 횟수");
    }
}
