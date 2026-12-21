package com.javaboard.service.system;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/**
 * Raises the admin alert {@value #KIND} when requests have been waiting for a database connection on every check for
 * the site setting {@value OperationsAlertSettings#POOL_WAIT_KEY} (60 seconds): the pool is used up (slow queries, a stuck transaction, too small a
 * pool). Reads the pool from memory every {@code javaboard.monitor.db-pool-interval} (20 seconds), no query; one
 * alert per spell, counted on the open alert while it lasts.
 */
@Component
public class DatabasePoolWatch {

    public static final String KIND = "DB_POOL_WAIT";

    private final DatabasePoolGauge gauge;
    private final AdminAlerts alerts;
    private final Supplier<Duration> limit;
    private Instant waitingSince;
    private boolean raised;

    @Autowired
    public DatabasePoolWatch(DatabasePoolGauge gauge, AdminAlerts alerts, OperationsAlertSettings settings) {
        this(gauge, alerts, settings::dbPoolWait);
    }

    DatabasePoolWatch(DatabasePoolGauge gauge, AdminAlerts alerts, Supplier<Duration> limit) {
        this.gauge = gauge;
        this.alerts = alerts;
        this.limit = limit;
    }

    @JobLabel("DB 연결 대기 확인")
    @Scheduled(fixedDelayString = "${javaboard.monitor.db-pool-interval:20s}",
            initialDelayString = "${javaboard.monitor.db-pool-interval:20s}")
    public void scheduledCheck() {
        check(Instant.now());
    }

    /** Checks the pool at {@code now}. */
    public synchronized void check(Instant now) {
        var usage = gauge.usage().orElse(null);
        if (usage == null || usage.waiting() == 0) {
            waitingSince = null;
            raised = false;
            return;
        }
        if (waitingSince == null) {
            waitingSince = now;
        }
        var wait = limit.get();
        if (!raised && Duration.between(waitingSince, now).compareTo(wait) >= 0) {
            raised = true;
            alerts.raise(KIND, "db-pool", "DB 연결 부족",
                    "요청이 " + wait.toSeconds() + "초 넘게 DB 연결을 기다리고 있습니다(사용 " + usage.active() + " / "
                            + usage.max() + ", 대기 " + usage.waiting() + "). 시스템 상태와 느린 쿼리를 확인하세요.");
        }
    }
}
