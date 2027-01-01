package com.javaboard.service.errorlog;

import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.ErrorPlace;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Raises the admin alert {@link #KIND} for a server error (사용자 요청: 머리글 빨간 줄 + 긴급 알림). The same error, by
 * its {@link ErrorPlace}, raises at most once per {@link #GAP} on this server, so a broken page hit
 * by every visitor does not write an alert per request; repeats are counted on the open alert. The alert holds the
 * error's type, place and request path, never the exception message (it may carry personal data and goes out by
 * mail): the full error is in 오류 기록.
 */
@Component
public class ServerErrorAlerts implements AdminAlertLinkSource {

    public static final String KIND = "SERVER_ERROR";
    static final Duration GAP = Duration.ofMinutes(10);
    private static final int REMEMBERED = 500;

    private final AdminAlerts alerts;
    private final Clock clock;
    private final Map<String, Instant> lastRaised = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Instant> eldest) {
            return size() > REMEMBERED;
        }
    };

    @Autowired
    public ServerErrorAlerts(AdminAlerts alerts) {
        this(alerts, Clock.systemUTC());
    }

    ServerErrorAlerts(AdminAlerts alerts, Clock clock) {
        this.alerts = alerts;
        this.clock = clock;
    }

    /** Raises for {@code error} answered with {@code status} on {@code method} {@code path}, unless raised lately. */
    public void raise(Throwable error, int status, String method, String path) {
        var key = ErrorPlace.of(error);
        if (!due(key)) {
            return;
        }
        alerts.raise(KIND, key, "서버 오류: " + error.getClass().getSimpleName(),
                status + " " + method + " " + path + "\n" + key);
    }

    /** The same for an error that a missing database connection caused: told by its title once the database is back. */
    public void raiseLater(Throwable error) {
        alerts.missed("서버 오류: " + error.getClass().getSimpleName());
    }

    private synchronized boolean due(String key) {
        var now = clock.instant();
        var last = lastRaised.get(key);
        if (last != null && Duration.between(last, now).compareTo(GAP) < 0) {
            return false;
        }
        lastRaised.put(key, now);
        return true;
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(KIND, ErrorLogQueryService.MENU, "/admin/error-logs", "오류 기록 보기"));
    }
}
