package com.javaboard.service.errorlog;

import com.javaboard.domain.errorlog.ServerError;
import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.service.system.DatabaseErrors;
import com.javaboard.service.system.ErrorPlace;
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
import java.util.HashMap;
import java.util.Map;

/**
 * Records an unexpected server error: in the application log with the request (method, path, account, address) and
 * the stack trace, and in {@code error_logs} for the admin screen "오류 기록". A request is recorded once however many
 * places see the error; past {@value #SAME_PER_MINUTE} records a minute of the same error (a broken page hit by every
 * visitor), or {@code javaboard.error-log.max-per-minute} of all, only the application log gets them. A browser that went away mid-answer is not an error. Recording never
 * fails the request. A 5xx error also raises the admin alert {@link ServerErrorAlerts#KIND} (the same error at most once
 * per ten minutes). An error for want of a database connection goes to the application log only: writing it would wait
 * for the same connection, holding the request twice as long. An error at a module's address goes to the module's own
 * records instead, under the same limits ({@link ModuleLogRouter}).
 */
@Component
public class ServerErrorLog {

    private static final Logger log = LoggerFactory.getLogger(ServerErrorLog.class);
    private static final String RECORDED = ServerErrorLog.class.getName() + ".RECORDED";

    private static final String CAUSED_BY = "Caused by: ";
    static final int SAME_PER_MINUTE = 10;

    private final ServerErrorWriter writer;
    private final ServerErrorAlerts alerts;
    private final ModuleLogRouter modules;
    private final int maxPerMinute;
    private final Clock clock;
    private Instant windowStart = Instant.MIN;
    private int inWindow;
    private final Map<String, Integer> ofPlace = new HashMap<>();

    @Autowired
    public ServerErrorLog(ServerErrorWriter writer, ServerErrorAlerts alerts, ModuleLogRouter modules,
                          @Value("${javaboard.error-log.max-per-minute:60}") int maxPerMinute) {
        this(writer, alerts, modules, maxPerMinute, Clock.systemUTC());
    }

    ServerErrorLog(ServerErrorWriter writer, ServerErrorAlerts alerts, ModuleLogRouter modules, int maxPerMinute,
                   Clock clock) {
        this.modules = modules;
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
        var module = modules.of(request);
        if (module.isPresent()) {
            if (withinLimit(ErrorPlace.of(error))) {
                modules.write(module.get(), new ModuleLogRecord(ModuleLogRecord.Kind.SERVER_ERROR, error.getClass().getName(),
                        shortened(stackTrace(error), ServerError.MAX_STACK_TRACE), true, status, origin.method(),
                        origin.path(), origin.userId(), origin.ipAddress(), origin.userAgent(), 1, Instant.now()));
            }
            return;
        }
        if (status >= 500) {
            alerts.raise(error, status, origin.method(), origin.path());
        }
        if (!withinLimit(ErrorPlace.of(error))) {
            return;
        }
        try {
            writer.save(new ServerError(status, origin.method(), origin.path(),
                    RequestOrigin.cut(error.getClass().getName(), ServerError.MAX_TYPE),
                    RequestOrigin.cut(error.getMessage(), ServerError.MAX_MESSAGE),
                    shortened(stackTrace(error), ServerError.MAX_STACK_TRACE),
                    origin.userId(), origin.ipAddress(), origin.userAgent()));
        } catch (RuntimeException e) {
            log.warn("Could not save the server error record: {}", e.toString());
        }
    }

    /** Whether this error may be recorded: {@value #SAME_PER_MINUTE} a minute of the same, so it leaves room for others. */
    private synchronized boolean withinLimit(String place) {
        var now = clock.instant();
        if (Duration.between(windowStart, now).compareTo(Duration.ofMinutes(1)) >= 0) {
            windowStart = now;
            inWindow = 0;
            ofPlace.clear();
        }
        if (inWindow >= maxPerMinute || ofPlace.getOrDefault(place, 0) >= SAME_PER_MINUTE) {
            return false;
        }
        inWindow++;
        ofPlace.merge(place, 1, Integer::sum);
        return true;
    }

    private static String stackTrace(Throwable error) {
        var text = new StringWriter();
        error.printStackTrace(new PrintWriter(text));
        return text.toString();
    }

    /** A trace longer than {@code max} loses its middle: its start, and the first cause at its end, are what tell the reason. */
    static String shortened(String trace, int max) {
        if (trace.length() <= max) {
            return trace;
        }
        int cause = trace.lastIndexOf("\n" + CAUSED_BY);
        if (cause < 0) {
            return trace.substring(0, max);
        }
        var end = RequestOrigin.cut(trace.substring(cause), max / 2);
        var gap = "\n\t... (가운데 줄임)";
        return trace.substring(0, max - gap.length() - end.length()) + gap + end;
    }
}
