package com.javaboard.service.analytics;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.domain.analytics.VisitLog;
import com.javaboard.domain.member.User;
import com.javaboard.repository.analytics.VisitLogRepository;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Writes a visitor's first visit of a day as a {@code visit_logs} row, in its own transaction apart from the page
 * request's. The row is unique per day and visitor, so other servers cannot count the same visitor twice. The day's
 * total ({@code daily_visit_stats}) is not written here: {@link DailyVisitors} adds it up in memory and writes it every
 * few seconds, so many first visits at once do not all update the same row.
 */
@Component
class VisitRecorder {

    private final VisitLogRepository logs;
    private final EntityManager entityManager;
    private final NewTransaction transaction;

    VisitRecorder(VisitLogRepository logs, EntityManager entityManager, NewTransaction transaction) {
        this.logs = logs;
        this.entityManager = entityManager;
        this.transaction = transaction;
    }

    /** True when the visitor is new on the day; false when already counted (here or on another server). */
    boolean record(LocalDate day, VisitorIdentity visitor) {
        try {
            transaction.run(() -> write(day, visitor));
            return true;
        } catch (DataIntegrityViolationException alreadyCounted) {
            return false;
        }
    }

    private void write(LocalDate day, VisitorIdentity visitor) {
        var user = visitor.member() ? entityManager.getReference(User.class, visitor.userId()) : null;
        // Only the hashed key and the member link are kept: no IP address, page, referrer or browser. Written through
        // the repository so that a row already there comes back as DataIntegrityViolationException (the entity
        // manager's own flush threw Hibernate's exception, so a visitor counted before a restart was written again and
        // logged as an error on every page).
        logs.saveAndFlush(new VisitLog(day, visitor.key(), user, null, null, null, null));
    }

    void removeLogsBefore(LocalDate day) {
        transaction.run(() -> logs.deleteBefore(day));
    }
}
