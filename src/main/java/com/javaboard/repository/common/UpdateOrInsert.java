package com.javaboard.repository.common;

import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;
import java.util.function.Supplier;

/**
 * Adds to a counter row without database-specific upserts (statistics tables): run the update, or insert a new row
 * when it changed none; when the insert loses a race (another request or server inserted the row) the update is tried
 * again. Each step is its own transaction apart from the caller's, since a failed insert aborts a PostgreSQL
 * transaction.
 */
@Component
public class UpdateOrInsert {

    private final EntityManager entityManager;
    private final NewTransaction transaction;

    public UpdateOrInsert(EntityManager entityManager, NewTransaction transaction) {
        this.entityManager = entityManager;
        this.transaction = transaction;
    }

    /**
     * {@code update} returns the number of rows it changed; {@code newRow} makes the entity to insert instead. False
     * when neither could be written (e.g. the row's parent no longer exists).
     */
    public boolean apply(IntSupplier update, Supplier<?> newRow) {
        if (update(update)) {
            return true;
        }
        try {
            transaction.run(() -> {
                entityManager.persist(newRow.get());
                entityManager.flush();
            });
            return true;
        } catch (DataIntegrityViolationException | ConstraintViolationException rowAppearedOrParentGone) {
            return update(update);
        }
    }

    /**
     * Writes many counter rows in one transaction of its own: for each item {@code update} (returns the number of rows
     * it changed), or {@code newRow} inserted when it changed none. Throws, with nothing written, when the transaction
     * fails (e.g. another server inserted one of the rows first); the caller keeps the items and tries them again
     * later, when the update finds the row.
     */
    public <T> void applyAll(Collection<T> items, ToIntFunction<T> update, Function<T, ?> newRow) {
        transaction.run(() -> {
            for (var item : items) {
                if (update.applyAsInt(item) == 0) {
                    entityManager.persist(newRow.apply(item));
                }
            }
            entityManager.flush();
        });
    }

    private boolean update(IntSupplier update) {
        Integer updated = transaction.get(() -> update.getAsInt());
        return updated != null && updated > 0;
    }
}
