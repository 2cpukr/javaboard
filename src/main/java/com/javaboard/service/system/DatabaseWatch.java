package com.javaboard.service.system;

import com.javaboard.config.SchedulingConfig;
import com.javaboard.service.slowquery.SlowQueryQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Tells administrators when the database is in trouble: it does not answer, refuses writes, or requests have been
 * waiting for a connection on every check for the site setting {@value OperationsAlertSettings#POOL_WAIT_KEY} (60
 * seconds; slow queries, a stuck transaction, too small a pool). Looks every {@code javaboard.monitor.db-interval} (20
 * seconds) on a thread of its own ({@link SchedulingConfig#DATABASE_WATCH}), because the other
 * scheduled jobs all stop waiting for the same database.
 * <p>
 * Once per spell, and once more when it is over, it publishes an {@link UrgentNotice}, which needs no database, and
 * raises the admin alert {@value #KIND} (at the end of the spell when it could not be written during it). The admin
 * alerts that could not be written meanwhile ({@link AdminAlerts#takeMissed}) are listed when the database is back.
 */
@Component
public class DatabaseWatch implements AdminAlertLinkSource {

    public static final String KIND = "DB_TROUBLE";
    private static final Logger log = LoggerFactory.getLogger(DatabaseWatch.class);
    /** How long no answer or no writes lasts before it is told: a restart of the database is over by then. */
    static final Duration SETTLE = Duration.ofSeconds(30);
    /** The same trouble is told again no sooner than this, so a database coming and going does not flood. */
    static final Duration AGAIN = Duration.ofMinutes(10);
    private static final String NO_ANSWER = "DB 응답 없음";
    private static final String READ_ONLY = "DB에 쓸 수 없음";
    private static final String POOL_SHORT = "DB 연결 부족";
    private static final String MISSED_JOBS = "DB가 잠깐 끊겨 실패한 작업";
    private static final String MISSED_ALERTS = "DB가 잠깐 끊긴 동안 생긴 알림";
    private static final Set<String> OWN_TITLES = Set.of(NO_ANSWER, READ_ONLY, POOL_SHORT, MISSED_JOBS, MISSED_ALERTS);
    private static final int MISSED_SHOWN = 5;

    private record Trouble(String key, String title, String message, Duration limit) {
    }

    private final HealthCheck health;
    private final DatabasePoolGauge gauge;
    private final AdminAlerts alerts;
    private final ApplicationEventPublisher events;
    private final Supplier<Duration> poolWaitSetting;
    private Duration poolWait = Duration.ofSeconds(OperationsAlertSettings.POOL_WAIT.defaultValue());
    private Instant since;
    private Trouble told;
    private boolean written;
    private final Map<String, Instant> lastTold = new HashMap<>();
    private Instant lastMissedTold = Instant.EPOCH;

    @Autowired
    public DatabaseWatch(HealthCheck health, DatabasePoolGauge gauge, AdminAlerts alerts,
                         ApplicationEventPublisher events, OperationsAlertSettings settings) {
        this(health, gauge, alerts, events, settings::dbPoolWait);
    }

    DatabaseWatch(HealthCheck health, DatabasePoolGauge gauge, AdminAlerts alerts, ApplicationEventPublisher events,
                  Supplier<Duration> poolWaitSetting) {
        this.health = health;
        this.gauge = gauge;
        this.alerts = alerts;
        this.events = events;
        this.poolWaitSetting = poolWaitSetting;
    }

    @JobLabel("DB 상태 확인")
    @Scheduled(fixedDelayString = "${javaboard.monitor.db-interval:20s}",
            initialDelayString = "${javaboard.monitor.db-interval:20s}",
            scheduler = SchedulingConfig.DATABASE_WATCH)
    public void scheduledCheck() {
        check(Instant.now());
    }

    /** Checks the database at {@code now}. */
    public synchronized void check(Instant now) {
        var trouble = trouble();
        if (trouble == null) {
            over(now);
            return;
        }
        if (since == null) {
            since = now;
        }
        if (told == null && !since.plus(trouble.limit()).isAfter(now)
                && !lastTold.getOrDefault(trouble.key(), Instant.EPOCH).plus(AGAIN).isAfter(now)) {
            told = trouble;
            lastTold.put(trouble.key(), now);
            events.publishEvent(new UrgentNotice(trouble.title(), trouble.message()));
            written = alerts.raise(KIND, trouble.key(), trouble.title(), trouble.message());
        }
    }

    private Trouble trouble() {
        var database = health.database();
        var pool = gauge.usage().orElse(new DatabasePoolGauge.Usage(0, 1, 0, 0));
        log.debug("Database {}, pool {}", database, pool);
        if (database == HealthCheck.Database.OK && pool.waiting() == 0) {
            return null;
        }
        if (database == HealthCheck.Database.READ_ONLY) {
            return new Trouble("db-read-only", READ_ONLY, "DB가 읽기에는 답하지만 쓰기를 받지 않습니다. 로그인·글쓰기가 "
                    + "되지 않을 수 있습니다. DB 서버의 로그, 디스크 남은 공간, 읽기 전용 설정을 확인하세요.", SETTLE);
        }
        if (database == HealthCheck.Database.NO_ANSWER && !pool.full()) {
            return new Trouble("db-no-answer", NO_ANSWER, "DB가 " + SETTLE.toSeconds() + "초 넘게 답하지 않습니다. 사이트 화면이 "
                    + "열리지 않을 수 있습니다. DB 서버가 켜져 있는지, 디스크가 찼는지, DB까지의 네트워크를 확인하세요.", SETTLE);
        }
        return new Trouble("db-pool", POOL_SHORT, "요청이 " + poolWait.toSeconds() + "초 넘게 DB 연결을 기다리고 있습니다(사용 "
                + pool.active() + " / " + pool.max() + ", 대기 " + pool.waiting() + "). 시스템 상태와 느린 쿼리를 확인하세요.",
                poolWait);
    }

    /** The database is well: ends the spell, and tells what could not be written meanwhile. */
    private void over(Instant now) {
        var ended = told;
        var lasted = since == null ? Duration.ZERO : Duration.between(since, now);
        since = null;
        told = null;
        if (ended != null) {
            var message = "'" + ended.title() + "' 상태가 약 " + Math.max(1, lasted.toMinutes()) + "분 만에 끝났습니다.";
            events.publishEvent(new UrgentNotice("DB 다시 정상", message));
            if (!written) {
                alerts.raise(KIND, ended.key(), ended.title(), ended.message() + "\n" + message);
            }
        }
        tellMissed(now);
        poolWait = poolWaitSetting.get();
    }

    private void tellMissed(Instant now) {
        if (lastMissedTold.plus(AGAIN).isAfter(now)) {
            return;
        }
        var missed = alerts.takeMissed();
        missed.removeAll(OWN_TITLES);
        if (missed.isEmpty()) {
            return;
        }
        lastMissedTold = now;
        var jobs = missed.stream().filter(title -> title.startsWith(AdminAlerts.JOB_FAILED_TITLE))
                .map(title -> title.substring(AdminAlerts.JOB_FAILED_TITLE.length())).toList();
        tell("missed-jobs", MISSED_JOBS, jobs);
        tell("missed-alerts", MISSED_ALERTS,
                missed.stream().filter(title -> !title.startsWith(AdminAlerts.JOB_FAILED_TITLE)).toList());
    }

    private void tell(String key, String title, List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        var message = names.stream().limit(MISSED_SHOWN).collect(Collectors.joining(", "))
                + (names.size() > MISSED_SHOWN ? " 외 " + (names.size() - MISSED_SHOWN) + "가지" : "")
                + ". DB는 다시 정상입니다.";
        events.publishEvent(new UrgentNotice(title, message));
        alerts.raise(KIND, key, title, message);
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(KIND, "missed-jobs", SystemStatusService.MENU,
                        SystemStatusService.JOBS_PATH, "예약 작업 보기"),
                new AdminAlertLink(KIND, "db-pool", SlowQueryQueryService.MENU,
                        "/admin/slow-queries", "느린 쿼리 보기"));
    }
}
