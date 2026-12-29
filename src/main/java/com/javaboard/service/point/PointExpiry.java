package com.javaboard.service.point;

import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.service.system.JobLabel;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.point.PointHistoryRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

/**
 * Expires points whose validity ended, every night just after midnight of the storage time zone (and on demand):
 * one transaction per member, so one member's failure or lock never holds up the rest. Runs whether or not the point
 * system is on (validity is a date); while the site is read-only it waits, and the first night after takes what came due.
 */
@Component
public class PointExpiry {

    private static final int BATCH = 200;

    private final PointHistoryRepository histories;
    private final PointLedger ledger;
    private final TransactionTemplate transactions;
    private final SiteRestrictions restrictions;

    public PointExpiry(PointHistoryRepository histories, PointLedger ledger, TransactionTemplate transactions,
                       SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.histories = histories;
        this.ledger = ledger;
        this.transactions = transactions;
    }

    @JobLabel("포인트 만료")
    @Scheduled(cron = "${javaboard.point.expire-cron:0 5 0 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void run() {
        if (!restrictions.readOnly()) {
            expireDue(Instant.now());
        }
    }

    /** Expires what is due by {@code now}; returns how many points went. */
    public long expireDue(Instant now) {
        long total = 0;
        while (true) {
            var users = transactions.execute(status -> histories.findUsersWithDue(now, PageRequest.of(0, BATCH)));
            if (users == null || users.isEmpty()) {
                return total;
            }
            for (var userId : users) {
                Long expired = transactions.execute(status -> ledger.expire(userId, now));
                total += expired == null ? 0 : expired;
            }
        }
    }
}
