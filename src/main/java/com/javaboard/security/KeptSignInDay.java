package com.javaboard.security;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.member.LastLoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.time.LocalDate;

/**
 * A member who stays signed in ({@link KeepSignedIn}) never signs in again, so the first page they open on a day
 * (storage time zone) counts as that day's sign-in: the last login time and address, and the daily sign-in points
 * ({@link LastLoginService}), as renewing its tokens does for the member app. The day is kept in the session, so every
 * other request of the day asks nothing of the database. Not a sign-in in the audit log.
 */
@Component
class KeptSignInDay implements HandlerInterceptor {

    /** The last day counted, as text. Sessions are stored in the database: the name must not change. */
    static final String DAY_ATTRIBUTE = "javaboard.session.SIGN_IN_DAY";
    /** An ordinary session idles out well before this. */
    private static final int KEPT_SECONDS = (int) Duration.ofDays(1).toSeconds();
    private static final Logger log = LoggerFactory.getLogger(KeptSignInDay.class);

    private final LastLoginService lastLogins;
    private final StorageTimeZone storageTimeZone;

    KeptSignInDay(LastLoginService lastLogins, StorageTimeZone storageTimeZone) {
        this.lastLogins = lastLogins;
        this.storageTimeZone = storageTimeZone;
    }

    /** The sign-in itself counts for its day. */
    void signedIn(HttpSession session) {
        session.setAttribute(DAY_ATTRIBUTE, today());
    }

    /** Whether the session is one that stays signed in. */
    static boolean kept(HttpSession session) {
        return session.getMaxInactiveInterval() >= KEPT_SECONDS;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(handler instanceof HandlerMethod) || authentication == null
                || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)) {
            return true;
        }
        var session = request.getSession(false);
        try {
            if (session != null && kept(session)
                    && !today().equals(session.getAttribute(DAY_ATTRIBUTE))) {
                // Marked first: a failure below is not tried again on every page.
                signedIn(session);
                lastLogins.record(principal.getUserId(), request.getRemoteAddr());
            }
        } catch (RuntimeException e) {
            log.warn("Could not count today's sign-in of user id {}", principal.getUserId(), e);
        }
        return true;
    }

    private String today() {
        return LocalDate.now(storageTimeZone.zone()).toString();
    }
}
