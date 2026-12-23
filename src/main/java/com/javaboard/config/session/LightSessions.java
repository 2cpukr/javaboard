package com.javaboard.config.session;

import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

import java.util.HashMap;
import java.util.Map;

/**
 * The session store with less to do for each request of a signed-in member. It took a read, a write and a second read:
 * <ul>
 * <li>the write noted the last access; {@link LightSession} notes it at most once a minute;</li>
 * <li>the second read comes from Spring Session's filter, which saves twice (when the answer is sent and when the
 * request ends) and before the second time looks the session up again, without using what it finds. Within one request
 * ({@link #during}) the session just saved answers that.</li>
 * </ul>
 * Every request still reads its session from the database first, so one ended meanwhile (signed out, on another device
 * too, a changed password) is gone with the next request, as before.
 */
public final class LightSessions<S extends Session> implements FindByIndexNameSessionRepository<LightSession<S>> {

    /** What one request, on one thread, saved last. */
    private static final class Saved {
        private LightSession<?> session;
    }

    private final FindByIndexNameSessionRepository<S> store;
    private final ThreadLocal<Saved> request = new ThreadLocal<>();

    LightSessions(FindByIndexNameSessionRepository<S> store) {
        this.store = store;
    }

    /** Work that may throw what a servlet filter does. */
    @FunctionalInterface
    interface Work<A extends Exception, B extends Exception> {

        void run() throws A, B;
    }

    /** Runs one request's {@code work}; the session it saves is remembered until it returns, on this thread only. */
    <A extends Exception, B extends Exception> void during(Work<A, B> work) throws A, B {
        var outer = request.get();
        request.set(new Saved());
        try {
            work.run();
        } finally {
            if (outer == null) {
                request.remove();
            } else {
                request.set(outer);
            }
        }
    }

    @Override
    public LightSession<S> createSession() {
        return new LightSession<>(store.createSession());
    }

    @Override
    public void save(LightSession<S> session) {
        store.save(session.stored());
        remember(session);
    }

    @Override
    @SuppressWarnings("unchecked")
    public LightSession<S> findById(String id) {
        var saved = request.get();
        if (saved != null && saved.session != null && saved.session.getId().equals(id)) {
            return (LightSession<S>) saved.session;
        }
        var found = store.findById(id);
        return found == null ? null : new LightSession<>(found);
    }

    @Override
    public void deleteById(String id) {
        store.deleteById(id);
        remember(null);
    }

    @Override
    public Map<String, LightSession<S>> findByIndexNameAndIndexValue(String indexName, String indexValue) {
        var found = new HashMap<String, LightSession<S>>();
        store.findByIndexNameAndIndexValue(indexName, indexValue).forEach((id, session) -> found.put(id, new LightSession<>(session)));
        return found;
    }

    private void remember(LightSession<S> session) {
        var saved = request.get();
        if (saved != null) {
            saved.session = session;
        }
    }
}
