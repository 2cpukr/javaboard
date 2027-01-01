package com.javaboard.controller.admin.analytics;

import com.javaboard.security.OAuthState;
import com.javaboard.security.admin.AdminAccess;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;

/**
 * An administrator's trip to Google and back to connect Analytics: only the browser that left can finish it, once, within
 * {@value #MINUTES} minutes. It comes back to {@link #CALLBACK} (register it at Google, with the secret admin path when
 * one is set).
 */
@Component
public class GoogleAnalyticsTrip {

    static final String CALLBACK = "/admin/google-analytics/callback";
    private static final int MINUTES = 10;
    // A fixed name: sessions are stored in the database and must survive renaming the class.
    private static final String ATTRIBUTE = "javaboard.google-analytics.TRIP";

    private record Trip(String state, Instant started) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    private final AdminAccess access;

    public GoogleAnalyticsTrip(AdminAccess access) {
        this.access = access;
    }

    /** Starts a trip; the {@code state} to send along. */
    String start(HttpServletRequest request) {
        var state = OAuthState.create();
        request.getSession().setAttribute(ATTRIBUTE, new Trip(state, Instant.now()));
        return state;
    }

    boolean finish(HttpServletRequest request, String state) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(ATTRIBUTE) instanceof Trip trip)) {
            return false;
        }
        session.removeAttribute(ATTRIBUTE);
        return OAuthState.matches(trip.state(), state) && trip.started().plus(Duration.ofMinutes(MINUTES)).isAfter(Instant.now());
    }

    /** The address Google sends the browser back to (absolute, with the secret admin path). */
    String callback(HttpServletRequest request) {
        return ServletUriComponentsBuilder.fromContextPath(request).path(access.prefix() + CALLBACK).build().toUriString();
    }
}
