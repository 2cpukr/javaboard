package com.javaboard.service.errorlog;

import com.javaboard.domain.errorlog.ServerError;
import com.javaboard.service.system.DatabaseErrors;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.DisconnectedClientHelper;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Records an unexpected server error: in the application log with the request (method, path, account, address) and
 * the stack trace, and in {@code error_logs} for the admin screen "오류 기록". A request is recorded once however many
 * places see the error; past {@code javaboard.error-log.max-per-minute} records a minute (a broken page hit by every
 * visitor) only the application log gets them. A browser that went away mid-answer is not an error. Recording never
 * fails the request. A 5xx error also raises the admin alert {@link ServerErrorAlerts#KIND} (the same error at most once
 * per ten minutes). An error for want of a database connection goes to the application log only: writing it would wait
 * for the same connection, holding the request twice as long.
 */
@Component
public class ServerErrorLog {

    private static final Logger log = LoggerFactory.getLogger(ServerErrorLog.class);
    private static final String RECORDED = ServerErrorLog.class.getName() + ".RECORDED";

    private final ServerErrorWriter writer;
    private final ServerErrorAlerts alerts;
    private final int maxPerMinute;
    private final Clock clock;
    private Instant windowStart = Instant.MIN;
    private int inWindow;

    @Autowired
    public ServerErrorLog(ServerErrorWriter writer, ServerErrorAlerts alerts,
                          @Value("${javaboard.error-log.max-per-minute:60}") int maxPerMinute) {
        this(writer, alerts, maxPerMinute, Clock.systemUTC());
    }

    ServerErrorLog(ServerErrorWriter writer, ServerErrorAlerts alerts, int maxPerMinute, Clock clock) {
        this.writer = writer;
        this.alerts = alerts;
        this.maxPerMinute = maxPerMinute;
        this.clock = clock;
    }

    public void record(HttpServletRequest request, Throwable error, int status) {
        if (request.getAttribute(RECORDED) != null || DisconnectedClientHelper.isClientDisconnectedException(error)) {
            return;
        }
        request.setAttribute(RECORDED, Boolean.TRUE);
        var origin = RequestOrigin.of(request, ServerError.MAX_PATH, ServerError.MAX_USER_AGENT);
        log.error("서버 오류 {}: {} {} user={} ip={}", status, origin.method(), origin.path(), origin.userId(),
                origin.ipAddress(), error);
        if (DatabaseErrors.noConnection(error)) {
            alerts.raiseLater(error);
            return;
        }
        if (status >= 500) {
            alerts.raise(error, status, origin.method(), origin.path());
        }
        if (!withinLimit()) {
            return;
        }
        try {
            writer.save(new ServerError(status, origin.method(), origin.path(),
                    RequestOrigin.cut(error.getClass().getName(), ServerError.MAX_TYPE),
                    RequestOrigin.cut(error.getMessage(), ServerError.MAX_MESSAGE),
                    RequestOrigin.cut(stackTrace(error), ServerError.MAX_STACK_TRACE),
                    origin.userId(), origin.ipAddress(), origin.userAgent()));
        } catch (RuntimeException e) {
            log.warn("Could not save the server error record: {}", e.toString());
        }
    }

    private synchronized boolean withinLimit() {
        var now = clock.instant();
        if (Duration.between(windowStart, now).compareTo(Duration.ofMinutes(1)) >= 0) {
            windowStart = now;
            inWindow = 0;
        }
        if (inWindow >= maxPerMinute) {
            return false;
        }
        inWindow++;
        return true;
    }

    private static String stackTrace(Throwable error) {
        var text = new StringWriter();
        error.printStackTrace(new PrintWriter(text));
        return text.toString();
    }
}
