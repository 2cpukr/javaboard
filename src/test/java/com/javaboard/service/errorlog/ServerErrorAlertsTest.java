package com.javaboard.service.errorlog;

import com.javaboard.service.system.AdminAlerts;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** A server error raises the admin alert once per ten minutes per error (type and place), never with its message. */
class ServerErrorAlertsTest {

    private final AdminAlerts alerts = mock(AdminAlerts.class);
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-20T00:00:00Z"));
    private final ServerErrorAlerts serverErrors = new ServerErrorAlerts(alerts, new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    });

    @Test
    void theSameErrorIsRaisedAgainOnlyAfterTenMinutes() {
        var error = failure("secret detail");
        serverErrors.raise(error, 500, "GET", "/a");
        now.set(now.get().plusSeconds(599));
        serverErrors.raise(failure("other detail"), 500, "GET", "/a");
        verify(alerts, times(1)).raise(eq(ServerErrorAlerts.KIND), startsWith("java.lang.IllegalStateException at "),
                eq("서버 오류: IllegalStateException"), startsWith("500 GET /a\n"));

        serverErrors.raise(new IllegalArgumentException("x"), 500, "POST", "/b");
        now.set(now.get().plusSeconds(1));
        serverErrors.raise(error, 500, "GET", "/a");
        verify(alerts, times(3)).raise(eq(ServerErrorAlerts.KIND), any(), any(), any());
        verify(alerts, times(0)).raise(any(), any(), any(), org.mockito.ArgumentMatchers.contains("detail"));
    }

    private static IllegalStateException failure(String message) {
        return new IllegalStateException(message);
    }
}
