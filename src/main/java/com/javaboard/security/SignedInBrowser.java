package com.javaboard.security;

import com.javaboard.domain.common.Sha256;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.session.Session;

import java.time.Instant;
import java.util.Objects;

/**
 * Which browser a signed-in web session belongs to: its User-Agent and the address it was last used from, kept in the
 * session itself so they are gone with it. The member sees them in 로그인한 기기 ({@code service/app/SignInDevices}).
 *
 * @param userAgent {@code null} for a session signed in before this was kept and not used since
 */
public record SignedInBrowser(String userAgent, String ipAddress, Instant lastUsed) {

    // Sessions are in the database: these names must not change.
    private static final String USER_AGENT_ATTRIBUTE = "javaboard.session.USER_AGENT";
    private static final String ADDRESS_ATTRIBUTE = "javaboard.session.ADDRESS";

    /** Notes the browser of {@code request} in its session; writes only what changed. */
    static void remember(HttpServletRequest request, HttpSession session) {
        put(session, USER_AGENT_ATTRIBUTE, SecurityFailureAuditor.userAgent(request));
        put(session, ADDRESS_ATTRIBUTE, request.getRemoteAddr());
    }

    private static void put(HttpSession session, String name, String value) {
        if (value != null && !Objects.equals(value, session.getAttribute(name))) {
            session.setAttribute(name, value);
        }
    }

    public static SignedInBrowser of(Session session) {
        return new SignedInBrowser(session.getAttribute(USER_AGENT_ATTRIBUTE),
                session.getAttribute(ADDRESS_ATTRIBUTE), session.getLastAccessedTime());
    }

    /**
     * Whether {@code session} would still be signed in with the next request: neither idled out nor left behind by a
     * changed password ({@link SessionAccountGuard} ends such a session only when it is used).
     */
    public static boolean usable(Session session, String passwordFingerprint) {
        return !session.isExpired()
                && passwordFingerprint.equals(session.getAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE));
    }

    /** Names the session on a page without giving it away: whoever knows a session's id is signed in with it. */
    public static String key(String sessionId) {
        return Sha256.hex(sessionId);
    }
}
