package com.javaboard.repository.common;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Tells memory copies that rows of an entity changed: {@link #onChange} runs its callback whenever JPA inserts,
 * updates or deletes such an entity, and again when that transaction ends, so a copy read while the change was not
 * yet committed is dropped too. A copy only has to register here; the code that changes the rows need not know about
 * it. Bulk JPQL or SQL updates and changes made directly in the database are not seen (copies expire on their own).
 */
@Component
public class EntityChanges {

    private record Watch(List<Class<?>> types, Runnable callback) {
    }

    private final List<Watch> watches = new CopyOnWriteArrayList<>();

    public EntityChanges(EntityManagerFactory entityManagerFactory) {
        var registry = entityManagerFactory.unwrap(SessionFactoryImplementor.class).getEventListenerRegistry();
        var listener = new Listener();
        registry.appendListeners(EventType.POST_INSERT, listener);
        registry.appendListeners(EventType.POST_UPDATE, listener);
        registry.appendListeners(EventType.POST_DELETE, listener);
    }

    /** Runs {@code callback} on every change of an entity of these types (subclasses included). */
    public void onChange(List<Class<?>> types, Runnable callback) {
        watches.add(new Watch(List.copyOf(types), callback));
    }

    private void changed(Object entity) {
        for (var watch : watches) {
            if (watch.types().stream().anyMatch(type -> type.isInstance(entity))) {
                watch.callback().run();
                afterTransaction(watch.callback());
            }
        }
    }

    /** Runs {@code work} when the current transaction ends (committed or rolled back); nothing outside one. */
    public static void afterTransaction(Runnable work) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    work.run();
                }
            });
        }
    }

    private final class Listener implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

        @Override
        public void onPostInsert(PostInsertEvent event) {
            changed(event.getEntity());
        }

        @Override
        public void onPostUpdate(PostUpdateEvent event) {
            changed(event.getEntity());
        }

        @Override
        public void onPostDelete(PostDeleteEvent event) {
            changed(event.getEntity());
        }

        @Override
        public boolean requiresPostCommitHandling(EntityPersister persister) {
            return false;
        }
    }
}
