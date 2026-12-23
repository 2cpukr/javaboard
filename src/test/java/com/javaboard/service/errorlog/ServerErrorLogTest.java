package com.javaboard.service.errorlog;

import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.domain.errorlog.ServerError;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.CannotCreateTransactionException;

import java.io.IOException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** The server error records: once per request, a per-minute cap, browsers that went away are not errors. */
class ServerErrorLogTest {

    private final List<ServerError> saved = new ArrayList<>();
    private final ServerErrorWriter writer = new ServerErrorWriter(null) {
        @Override
        public void save(ServerError error) {
            saved.add(error);
        }
    };
    private final ServerErrorAlerts alerts = mock(ServerErrorAlerts.class);

    @Test
    void aRequestIsRecordedOnceAndPastTheCapOnlyTheApplicationLogGetsIt() {
        var log = new ServerErrorLog(writer, alerts, mock(ModuleLogRouter.class), 2, Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC));
        var first = request();
        log.record(first, new IllegalStateException("one"), 500);
        log.record(first, new IllegalStateException("again"), 500);
        log.record(request(), new IllegalStateException("two"), 500);
        log.record(request(), new IllegalStateException("three"), 500);

        assertThat(saved).extracting(ServerError::getMessage).containsExactly("one", "two");
        assertThat(saved.getFirst().getPath()).isEqualTo("/boards/free");
        verify(alerts, times(3)).raise(any(IllegalStateException.class), eq(500), eq("GET"), eq("/boards/free"));
    }

    @Test
    void oneErrorOverAndOverLeavesRoomForOthersInTheMinute() {
        var log = new ServerErrorLog(writer, alerts, mock(ModuleLogRouter.class), 60, Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC));
        for (int i = 0; i < 90; i++) {
            log.record(request(), new IllegalStateException("same"), 500);
        }
        log.record(request(), new IllegalArgumentException("other"), 500);
        assertThat(saved).hasSize(ServerErrorLog.SAME_PER_MINUTE + 1);
        assertThat(saved.getLast().getMessage()).isEqualTo("other");
    }

    @Test
    void aLongTraceKeepsItsStartAndTheFirstCause() {
        var trace = "java.lang.IllegalStateException: top" + "\n\tat a.B.c(B.java:1)".repeat(1_000)
                + "\nCaused by: middle" + "\n\tat d.E.f(E.java:2)".repeat(500) + "\nCaused by: the reason\n\tat g.H.i(H.java:3)";
        var kept = ServerErrorLog.shortened(trace, 2_000);
        assertThat(kept).hasSize(2_000).startsWith("java.lang.IllegalStateException: top").contains("가운데 줄임")
                .endsWith("\nCaused by: the reason\n\tat g.H.i(H.java:3)");
        assertThat(ServerErrorLog.shortened("short", 2_000)).isEqualTo("short");
    }

    @Test
    void aBrowserThatWentAwayIsNotAnError() {
        var log = new ServerErrorLog(writer, alerts, mock(ModuleLogRouter.class), 10, Clock.systemUTC());
        log.record(request(), new IOException("Broken pipe"), 500);
        assertThat(saved).isEmpty();
        verify(alerts, never()).raise(any(), anyInt(), any(), any());
    }

    @Test
    void anErrorForWantOfAConnectionDoesNotWaitForAnotherToBeRecorded() {
        var log = new ServerErrorLog(writer, alerts, mock(ModuleLogRouter.class), 10, Clock.systemUTC());
        var noConnection = new CannotCreateTransactionException("Could not open JPA EntityManager for transaction",
                new SQLTransientConnectionException("Connection is not available, request timed out after 5000ms"));
        log.record(request(), noConnection, 500);
        log.record(request(), new DataAccessResourceFailureException("broken", new SQLException("I/O error", "08006")), 500);
        assertThat(saved).isEmpty();
        verify(alerts, never()).raise(any(), anyInt(), any(), any());
        verify(alerts).raiseLater(noConnection);

        log.record(request(), new DataAccessResourceFailureException("other", new SQLException("no table", "42P01")), 500);
        assertThat(saved).hasSize(1);
    }

    private static MockHttpServletRequest request() {
        var request = new MockHttpServletRequest("GET", "/boards/free");
        request.setQueryString("q=secret");
        request.setRemoteAddr("192.0.2.1");
        return request;
    }
}
