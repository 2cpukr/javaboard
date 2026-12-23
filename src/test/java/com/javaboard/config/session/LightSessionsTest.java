package com.javaboard.config.session;

import org.junit.jupiter.api.Test;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.MapSession;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What a request reads and writes of its session, and that nothing of it reaches another request. */
class LightSessionsTest {

    /** A store that notes what it is asked. */
    private static final class Store implements FindByIndexNameSessionRepository<MapSession> {
        private final Map<String, MapSession> rows = new HashMap<>();
        private final List<String> asked = new ArrayList<>();

        @Override
        public MapSession createSession() {
            return new MapSession();
        }

        @Override
        public void save(MapSession session) {
            rows.put(session.getId(), new MapSession(session));
        }

        @Override
        public MapSession findById(String id) {
            asked.add(id);
            var row = rows.get(id);
            return row == null ? null : new MapSession(row);
        }

        @Override
        public void deleteById(String id) {
            rows.remove(id);
        }

        @Override
        public Map<String, MapSession> findByIndexNameAndIndexValue(String indexName, String indexValue) {
            return Map.copyOf(rows);
        }
    }

    private final Store store = new Store();
    private final LightSessions<MapSession> sessions = new LightSessions<>(store);

    private String stored() {
        var session = sessions.createSession();
        sessions.save(session);
        return session.getId();
    }

    @Test
    void theSessionJustSavedIsNotReadAgainWithinTheRequest() {
        var id = stored();
        for (int request = 1; request <= 2; request++) {
            store.asked.clear();
            sessions.during(() -> {
                var session = sessions.findById(id);
                sessions.save(session);
                assertThat(sessions.findById(id)).isSameAs(session);
            });
            assertThat(store.asked).as("each request reads it first").containsExactly(id);
        }
        store.asked.clear();
        sessions.findById(id);
        sessions.save(sessions.findById(id));
        sessions.findById(id);
        assertThat(store.asked).as("outside a request nothing is remembered").hasSize(3);
    }

    @Test
    void aSessionEndedMeanwhileIsGone() {
        var id = stored();
        sessions.during(() -> {
            sessions.save(sessions.findById(id));
            sessions.deleteById(id);
            assertThat(sessions.findById(id)).as("signed out in this request").isNull();
        });
        var other = stored();
        sessions.during(() -> sessions.save(sessions.findById(other)));
        store.deleteById(other);
        sessions.during(() -> assertThat(sessions.findById(other)).as("ended elsewhere: gone with the next request").isNull());
    }

    @Test
    void aChangedIdIsNotAnsweredWithTheOldOne() {
        var id = stored();
        sessions.during(() -> {
            var session = sessions.findById(id);
            sessions.save(session);
            var changed = session.changeSessionId();
            assertThat(sessions.findById(changed)).isSameAs(session);
            store.rows.remove(id);
            assertThat(sessions.findById(id)).isNull();
        });
    }

    @Test
    void theLastAccessIsNotedOnceAMinuteAndSoonerForAShortSession() {
        var start = Instant.parse("2026-12-23T00:00:00Z");
        var session = new LightSession<>(new MapSession());
        session.setLastAccessedTime(start);
        var set = session.getLastAccessedTime();
        assertThat(noted(session, set, 59)).isEqualTo(set);
        assertThat(noted(session, set, 60)).isEqualTo(set.plusSeconds(60));

        session.setMaxInactiveInterval(Duration.ofMinutes(5));
        var again = session.getLastAccessedTime();
        assertThat(noted(session, again, 9)).isEqualTo(again);
        assertThat(noted(session, again, 10)).isEqualTo(again.plusSeconds(10));

        session.setMaxInactiveInterval(Duration.ofSeconds(-1));
        var endless = session.getLastAccessedTime();
        assertThat(noted(session, endless, 59)).isEqualTo(endless);
    }

    private static Instant noted(LightSession<MapSession> session, Instant from, int seconds) {
        session.setLastAccessedTime(from.plusSeconds(seconds));
        return session.getLastAccessedTime();
    }
}
