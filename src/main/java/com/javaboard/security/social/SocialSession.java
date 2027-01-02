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
 * the member's request to link a provider (or to confirm who they are with it, 본인 재확인) while it is at the provider.
 * The waiting account expires after the administrator's {@link SocialSignupWait} time, a request after
 * {@value #MINUTES} minutes.
 * Attribute names are fixed strings: sessions are stored in the database.
 */
public final class SocialSession {

    static final long MINUTES = 10;
    private static final Duration LIFETIME = Duration.ofMinutes(MINUTES);
    private static final String PENDING = "javaboard.social.PENDING";
    private static final String LINK = "javaboard.social.LINK";
    private static final String REAUTH = "javaboard.social.REAUTH";
    private static final String AGAIN = "javaboard.social.AGAIN";
    private static final String CONNECT = "javaboard.social.CONNECT";
    /** On the way from the page of a mailed link to the provider ({@link SocialStart#connectPage}). */
    static final String CONNECT_PARAMETER = "connect";
    private static final String JOIN = "javaboard.social.JOIN";
    /** On the links of the sign-up page's SNS buttons (fragments/social.html). */
    public static final String JOIN_PARAMETER = "join";

    private SocialSession() {
    }

    /** An SNS account waiting for sign-up details or the existing account's password. */
    record Pending(SocialProfile profile, Instant expiresAt, int sessionSeconds) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** A signed-in member linking {@code provider} to their account. */
    record LinkRequest(Long userId, String provider, Instant expiresAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /** Connecting another SNS account through a mailed link: the mail's id, and the provider while the browser is there. */
    record ConnectRequest(Long mailId, String provider, Instant expiresAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    /**
     * Keeps the SNS account for {@code wait}. The session is kept at least as long (it would otherwise end after the
     * usual idle time first) and goes back to its own idle time when the account is cleared.
     */
    public static void hold(HttpServletRequest request, SocialProfile profile, Duration wait) {
        var session = request.getSession(true);
        int own = session.getAttribute(PENDING) instanceof Pending earlier ? earlier.sessionSeconds()
                : session.getMaxInactiveInterval();
        session.setAttribute(PENDING, new Pending(profile, Instant.now().plus(wait), own));
        if (own > 0 && own < wait.toSeconds()) {
            session.setMaxInactiveInterval((int) wait.toSeconds());
        }
    }

    /** The SNS account waiting in this session, while it has not expired. */
    public static Optional<SocialProfile> pending(HttpServletRequest request) {
        return attribute(request, PENDING, Pending.class)
                .filter(pending -> Instant.now().isBefore(pending.expiresAt()))
                .map(Pending::profile);
    }

    public static void clearPending(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null && session.getAttribute(PENDING) instanceof Pending pending) {
            session.removeAttribute(PENDING);
            session.setMaxInactiveInterval(pending.sessionSeconds());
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

    /** Remembers the mailed link and the {@code provider} chosen on its page, before sending the browser there. */
    public static void requestConnect(HttpServletRequest request, Long mailId, String provider) {
        request.getSession(true).setAttribute(CONNECT, new ConnectRequest(mailId, provider, Instant.now().plus(LIFETIME)));
    }

    /**
     * An SNS sign-in starts: one that does not come from the mailed link's page is an ordinary one, perhaps another
     * person's in the same browser, and must not be connected to that account.
     */
    public static void startConnect(HttpServletRequest request) {
        if (request.getParameter(CONNECT_PARAMETER) == null) {
            clearConnect(request);
        }
    }

    /** Takes the mail whose link sent this browser to {@code provider}; its page still knows it ({@link #connecting}). */
    static Optional<Long> takeConnectRequest(HttpServletRequest request, String provider) {
        var asked = attribute(request, CONNECT, ConnectRequest.class)
                .filter(found -> provider.equals(found.provider()) && Instant.now().isBefore(found.expiresAt()));
        asked.ifPresent(found -> request.getSession().setAttribute(CONNECT,
                new ConnectRequest(found.mailId(), null, Instant.now().plus(LIFETIME))));
        return asked.map(ConnectRequest::mailId);
    }

    /** The mail whose link this browser opened, for its page after the provider's answer. */
    public static Optional<Long> connecting(HttpServletRequest request) {
        return attribute(request, CONNECT, ConnectRequest.class)
                .filter(found -> Instant.now().isBefore(found.expiresAt())).map(ConnectRequest::mailId);
    }

    static void clearConnect(HttpServletRequest request) {
        attribute(request, CONNECT, ConnectRequest.class).ifPresent(found -> request.getSession().removeAttribute(CONNECT));
    }

    /** The SNS sign-in about to start is for the app to confirm who its member is ({@link #asksAgain}). */
    public static void requestAgain(HttpServletRequest request) {
        request.getSession(true).setAttribute(AGAIN, true);
    }

    /**
     * Whether the SNS sign-in that starts now must be signed in to again, even in a browser signed in at the provider
     * ({@link SocialProvider#signInAgainParameters}): linking an account (also through a mailed link) or confirming who the member is.
     */
    public static boolean asksAgain(HttpServletRequest request, String provider) {
        var forApp = attribute(request, AGAIN, Boolean.class);
        forApp.ifPresent(found -> request.getSession().removeAttribute(AGAIN));
        return forApp.isPresent() || waiting(request, LINK, provider) || waiting(request, REAUTH, provider)
                || attribute(request, CONNECT, ConnectRequest.class).filter(found -> provider.equals(found.provider())).isPresent();
    }

    private static boolean waiting(HttpServletRequest request, String name, String provider) {
        return attribute(request, name, LinkRequest.class)
                .filter(found -> found.provider().equals(provider) && Instant.now().isBefore(found.expiresAt())).isPresent();
    }

    /** An SNS sign-in starts: remembers whether a button of the sign-up page started it, until {@link #takeJoin}. */
    public static void startJoin(HttpServletRequest request) {
        if (request.getParameter(JOIN_PARAMETER) != null) {
            request.getSession(true).setAttribute(JOIN, true);
        } else {
            takeJoin(request);
        }
    }

    /** Takes (and forgets) whether the SNS sign-in under way was started to sign up. */
    static boolean takeJoin(HttpServletRequest request) {
        var join = attribute(request, JOIN, Boolean.class);
        join.ifPresent(found -> request.getSession().removeAttribute(JOIN));
        return join.orElse(false);
    }

    private static <T> Optional<T> attribute(HttpServletRequest request, String name, Class<T> type) {
        HttpSession session = request.getSession(false);
        return session != null && type.isInstance(session.getAttribute(name))
                ? Optional.of(type.cast(session.getAttribute(name))) : Optional.empty();
    }
}
