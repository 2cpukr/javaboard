package com.javaboard.service.presence;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.domain.presence.CurrentVisitor;
import com.javaboard.repository.presence.CurrentVisitorRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Current visitors in the {@code current_visitors} table, without database-specific upserts ({@link UpdateOrInsert}:
 * update the row, else insert it, and update again when another request inserted it first — also when Hibernate
 * reports the lost race as its own constraint exception, which the load test showed as warnings).
 */
@Component
@ConditionalOnProperty(name = "javaboard.presence.store", havingValue = "db", matchIfMissing = true)
class DatabasePresenceStore implements PresenceStore {

    private final CurrentVisitorRepository visitors;
    private final UpdateOrInsert updateOrInsert;
    private final NewTransaction transaction;

    DatabasePresenceStore(CurrentVisitorRepository visitors, UpdateOrInsert updateOrInsert, NewTransaction transaction) {
        this.visitors = visitors;
        this.updateOrInsert = updateOrInsert;
        this.transaction = transaction;
    }

    @Override
    public void touch(String visitorKey, Instant at) {
        updateOrInsert.apply(() -> visitors.touch(visitorKey, at), () -> new CurrentVisitor(visitorKey, at));
    }

    @Override
    public Count countWithMembersSince(Instant since) {
        var row = transaction.get(() -> visitors.countWithMembersSince(since)).getFirst();
        return new Count(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
    }

    @Override
    public void removeBefore(Instant before) {
        transaction.run(() -> visitors.deleteBefore(before));
    }
}
