package com.javaboard.security;

import com.javaboard.service.member.LastLoginService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.time.Instant;
import java.util.Optional;

/**
 * When the signed-in administrator signed in to the admin pages this time and the time before, for the header: a time
 * they do not remember tells them someone else was there. Read once at sign-in and kept in the session, so the pages
 * cost no query.
 *
 * @param previous {@code null} when the security log has no earlier admin sign-in
 */
public record AdminSignInTimes(Instant previous, Instant current) {

    private static final Logger log = LoggerFactory.getLogger(AdminSignInTimes.class);
    // Sessions are in the database: these names must not change.
    private static final String PREVIOUS_ATTRIBUTE = "javaboard.admin.PREVIOUS_SIGN_IN";
    private static final String CURRENT_ATTRIBUTE = "javaboard.admin.SIGN_IN";

    /** Before {@code next}, which records this sign-in. A failed read never blocks it: the header then shows no times. */
    static AuthenticationSuccessHandler noting(LastLoginService logins, AuthenticationSuccessHandler next) {
        return (request, response, authentication) -> {
            if (authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) {
                note(logins, request, principal.getUserId());
            }
            next.onAuthenticationSuccess(request, response, authentication);
        };
    }

    private static void note(LastLoginService logins, HttpServletRequest request, Long userId) {
        var session = request.getSession();
        // The session may go on from an earlier sign-in on this browser.
        session.removeAttribute(PREVIOUS_ATTRIBUTE);
        session.removeAttribute(CURRENT_ATTRIBUTE);
        try {
            logins.lastAdminSignIn(userId).ifPresent(time -> session.setAttribute(PREVIOUS_ATTRIBUTE, time));
            session.setAttribute(CURRENT_ATTRIBUTE, Instant.now());
        } catch (RuntimeException e) {
            log.warn("Could not read the previous admin sign-in of user id {}", userId, e);
        }
    }

    /** Empty for a session signed in before this was kept. */
    public static Optional<AdminSignInTimes> of(HttpServletRequest request) {
        var session = request.getSession(false);
        return session != null && session.getAttribute(CURRENT_ATTRIBUTE) instanceof Instant current
                ? Optional.of(new AdminSignInTimes((Instant) session.getAttribute(PREVIOUS_ATTRIBUTE), current))
                : Optional.empty();
    }
}
