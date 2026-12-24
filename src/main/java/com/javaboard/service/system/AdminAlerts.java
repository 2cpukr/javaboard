package com.javaboard.service.system;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.system.AdminAlert;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.system.AdminAlertRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Alerts for administrators (V80 {@code admin_alerts}). {@link #raise} writes in its own transaction and never throws,
 * so raising cannot stop the work that raised it; a repeat of an open alert of the same kind and key is counted on it.
 * Administrators who may read the system status menu see how many are open on every admin page (layout banner, the
 * count cached {@value #COUNT_CACHE_SECONDS} seconds) and the alerts on the system status screen until one confirms
 * them ({@code ADMIN_ALERT_CONFIRM} in the admin audit log). Scheduled jobs raise {@link #JOB_MISSED} and
 * {@link #JOB_FAILED} ({@link ScheduledJobWatch} watches every {@code @Scheduled} method). Each raise is published as
 * {@link AdminAlertRaised} (긴급 알림 send some kinds on Telegram).
 * Confirmed alerts are deleted after {@value #KEEP_DAYS} days.
 */
@Service
public class AdminAlerts {

    /** A scheduled job did not run when it was due; found when it caught up. */
    public static final String JOB_MISSED = "JOB_MISSED";
    /** A scheduled job ran and failed. */
    public static final String JOB_FAILED = "JOB_FAILED";
    /** What the title of a {@link #JOB_FAILED} alert starts with, before the job's label. */
    public static final String JOB_FAILED_TITLE = "예약 작업 실패: ";
    static final long COUNT_CACHE_SECONDS = 30;
    private static final int CONFIRMED_SHOWN = 20;
    private static final int MISSED_KEPT = 100;
    /** A repeat after this long is a new incident, not the same one going on. */
    static final Duration QUIET = Duration.ofHours(2);
    /** Confirmed alerts older than this are deleted as new ones open. */
    static final int KEEP_DAYS = 90;
    private static final Logger log = LoggerFactory.getLogger(AdminAlerts.class);

    private final AdminAlertRepository alerts;
    private final NewTransaction transaction;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final Set<String> missed = new LinkedHashSet<>();
    private volatile long openCount = -1;
    private volatile Instant countedAt = Instant.EPOCH;

    public AdminAlerts(AdminAlertRepository alerts, NewTransaction transaction, AuditRecorder auditRecorder,
                       ApplicationEventPublisher events) {
        this.alerts = alerts;
        this.events = events;
        this.transaction = transaction;
        this.auditRecorder = auditRecorder;
    }

    /**
     * Raises an alert of {@code kind} about {@code key} (e.g. a job, an IP address), or counts it on the open one.
     * {@code title} and {@code message} are shown to administrators: no secrets, no more personal data than needed.
     * Returns whether it was written; one that was not is told by its title later ({@link #missed}).
     */
    public boolean raise(String kind, String key, String title, String message) {
        log.error("Admin alert {} {} ({}): {}", kind, key, title, message);
        try {
            var now = Instant.now();
            var cutKind = AdminAlert.cut(kind, AdminAlert.MAX_KIND);
            var cutKey = AdminAlert.cut(key, AdminAlert.MAX_KEY);
            var raised = transaction.get(() -> alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(cutKind, cutKey)
                    .map(open -> {
                        boolean tell = news(open, now);
                        open.repeat(message, now);
                        return new AdminAlertRaised(open.getId(), kind, key, title, message, open.getOccurrences(), tell);
                    })
                    .orElseGet(() -> {
                        alerts.deleteByConfirmedAtBefore(now.minus(Duration.ofDays(KEEP_DAYS)));
                        return new AdminAlertRaised(alerts.save(new AdminAlert(kind, key, title, message, now)).getId(),
                                kind, key, title, message, 1, true);
                    }));
            events.publishEvent(raised);
            return true;
        } catch (RuntimeException e) {
            log.error("Admin alert {} {} not recorded: {}", kind, key, e.getMessage());
            missed(title);
            return false;
        } finally {
            openCount = -1;
        }
    }

    /** Whether a repeat of an open alert is news: quiet for {@link #QUIET} before it, or another day since it opened. */
    private static boolean news(AdminAlert open, Instant now) {
        return Duration.between(open.getLastAt(), now).compareTo(QUIET) >= 0
                || Duration.between(open.getFirstAt(), now).toDays() > Duration.between(open.getFirstAt(), open.getLastAt()).toDays();
    }

    /** Keeps the title of something administrators should hear of once the database can be written again. */
    public void missed(String title) {
        synchronized (missed) {
            if (missed.size() < MISSED_KEPT) {
                missed.add(title);
            }
        }
    }

    /** The titles kept by {@link #missed}, each once, and forgets them ({@link DatabaseWatch} tells them). */
    public Set<String> takeMissed() {
        synchronized (missed) {
            var taken = new LinkedHashSet<>(missed);
            missed.clear();
            return taken;
        }
    }

    /** How many alerts no administrator has confirmed; 0 when it cannot be read. */
    public long openCount() {
        var now = Instant.now();
        if (openCount < 0 || Duration.between(countedAt, now).getSeconds() >= COUNT_CACHE_SECONDS) {
            try {
                openCount = alerts.countByConfirmedAtIsNull();
                countedAt = now;
            } catch (RuntimeException e) {
                return 0;
            }
        }
        return openCount;
    }

    @Transactional(readOnly = true)
    public List<AdminAlert> open() {
        return alerts.findByConfirmedAtIsNullOrderByLastAtDesc();
    }

    /** The latest confirmed alerts, for the record. */
    @Transactional(readOnly = true)
    public List<AdminAlert> confirmed() {
        return alerts.findByConfirmedAtIsNotNullOrderByConfirmedAtDesc(PageRequest.of(0, CONFIRMED_SHOWN));
    }

    /** An administrator has seen the alert (and dealt with it); 404 when there is no open one. */
    @Transactional
    public void confirm(Long id) {
        var alert = alerts.findById(id).filter(found -> found.getConfirmedAt() == null)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "확인할 알림이 없습니다."));
        alert.confirm(Instant.now());
        auditRecorder.recordAdminAction(AuditAction.ADMIN_ALERT_CONFIRM, String.valueOf(id), "kind=" + alert.getKind());
        openCount = -1;
    }
}
