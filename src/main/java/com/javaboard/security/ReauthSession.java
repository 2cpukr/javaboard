package com.javaboard.security;

import com.javaboard.service.member.reauth.ReauthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.Optional;

/**
 * The web's confirmation once more (본인 재확인, {@link ReauthService}): kept in the signed-in browser's session for
 * {@link ReauthService#LIFETIME}, for the member who confirmed. The attribute name is a fixed string: sessions are
 * stored in the database.
 */
public final class ReauthSession {

    private static final String ATTRIBUTE = "javaboard.member.REAUTH";

    private ReauthSession() {
    }

    record Confirmed(Long userId, Instant until) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** The member just confirmed who they are. */
    public static void confirm(HttpServletRequest request, Long userId) {
        request.getSession(true).setAttribute(ATTRIBUTE, new Confirmed(userId, Instant.now().plus(ReauthService.LIFETIME)));
    }

    /** Whether {@code userId} confirmed in this session and it has not run out. */
    public static boolean confirmed(HttpServletRequest request, Long userId) {
        return until(request, userId).isPresent();
    }

    /** Until when the confirmation of {@code userId} lasts, while it does. */
    public static Optional<Instant> until(HttpServletRequest request, Long userId) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(ATTRIBUTE) instanceof Confirmed confirmed
                && confirmed.userId().equals(userId) && Instant.now().isBefore(confirmed.until())
                ? Optional.of(confirmed.until()) : Optional.empty();
    }
}
