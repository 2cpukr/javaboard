package com.javaboard.service.collection.visits;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.collection.CollectionVisitStatRepository;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Collections' visit numbers are kept for one year; the nightly job deletes the days before that. */
@Component
public class CollectionVisitRetention {

    private final CollectionVisitStatRepository stats;
    private final CollectionVisits visits;

    CollectionVisitRetention(CollectionVisitStatRepository stats, CollectionVisits visits) {
        this.stats = stats;
        this.visits = visits;
    }

    @JobLabel("1년 지난 글 모음 방문 수 지우기")
    @Scheduled(cron = "${javaboard.collection.visits.retention-cron:0 50 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public void run() {
        stats.deleteBefore(visits.today().minusYears(1));
    }
}
