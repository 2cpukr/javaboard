package com.javaboard.security.social;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * What an SNS sign-in leaves in the (not signed-in) session between the provider's answer and the next page, and
 * the member's request to link a provider (or to confirm who they are with it, 본인 재확인) while it is at the provider. Both expire after {@value #MINUTES} minutes.
 * Attribute names are fixed strings: sessions are stored in the database.
 */
public final class SocialSession {

    static final long MINUTES = 10;
    private static final Duration LIFETIME = Duration.ofMinutes(MINUTES);
    private static final String PENDING = "javaboard.social.PENDING";
    private static final String LINK = "javaboard.social.LINK";
    private static final String REAUTH = "javaboard.social.REAUTH";

    private SocialSession() {
    }

    /** An SNS account waiting for sign-up details or the existing account's password. */
    record Pending(SocialProfile profile, Instant expiresAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** A signed-in member linking {@code provider} to their account. */
    record LinkRequest(Long userId, String provider, Instant expiresAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    public static void hold(HttpServletRequest request, SocialProfile profile) {
        request.getSession(true).setAttribute(PENDING, new Pending(profile, Instant.now().plus(LIFETIME)));
    }

    /** The SNS account waiting in this session, while it has not expired. */
    public static Optional<SocialProfile> pending(HttpServletRequest request) {
        return attribute(request, PENDING, Pending.class)
                .filter(pending -> Instant.now().isBefore(pending.expiresAt()))
                .map(Pending::profile);
    }

    public static void clearPending(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(PENDING);
        }
    }

    /** Remembers that the signed-in member asked to link {@code provider}, before sending them to it. */
    public static void requestLink(HttpServletRequest request, Long userId, String provider) {
        request.getSession(true).setAttribute(LINK, new LinkRequest(userId, provider, Instant.now().plus(LIFETIME)));
    }

    /** Takes (and forgets) this session's link request for {@code provider}, while it has not expired. */
    static Optional<Long> takeLinkRequest(HttpServletRequest request, String provider) {
        var link = attribute(request, LINK, LinkRequest.class);
        link.ifPresent(found -> request.getSession().removeAttribute(LINK));
        return link.filter(found -> found.provider().equals(provider) && Instant.now().isBefore(found.expiresAt()))
                .map(LinkRequest::userId);
    }

    /** Remembers that the signed-in member confirms who they are with {@code provider}, before sending them to it. */
    public static void requestReauth(HttpServletRequest request, Long userId, String provider) {
        request.getSession(true).setAttribute(REAUTH, new LinkRequest(userId, provider, Instant.now().plus(LIFETIME)));
    }

    /** Takes (and forgets) this session's confirmation request for {@code provider}, while it has not expired. */
    static Optional<Long> takeReauthRequest(HttpServletRequest request, String provider) {
        var asked = attribute(request, REAUTH, LinkRequest.class);
        asked.ifPresent(found -> request.getSession().removeAttribute(REAUTH));
        return asked.filter(found -> found.provider().equals(provider) && Instant.now().isBefore(found.expiresAt()))
                .map(LinkRequest::userId);
    }

    private static <T> Optional<T> attribute(HttpServletRequest request, String name, Class<T> type) {
        HttpSession session = request.getSession(false);
        return session != null && type.isInstance(session.getAttribute(name))
                ? Optional.of(type.cast(session.getAttribute(name))) : Optional.empty();
    }
}
