package com.javaboard.security.github;

import com.javaboard.security.admin.AdminAccess;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.Serial;
import java.io.Serializable;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * A trip to GitHub and back for an administrator's second sign-in step: what it is for, kept in the session with a
 * random {@code state} that GitHub sends back, so only the browser that left can finish it, once, within
 * {@value #MINUTES} minutes. Every trip comes back to one address, {@link #CALLBACK} (register it at the OAuth app,
 * with the secret admin path when one is set). A confirmed GitHub account may then switch the administrator to OTP
 * for a few minutes ({@link #allowOtpSwitch}).
 */
@Component
public class GithubFlows {

    public static final String START = "/admin/login/github";
    public static final String CALLBACK = "/admin/login/github/callback";
    public static final int MINUTES = 10;

    /** The page that moves on to GitHub. */
    static final String VIEW = "admin/github-continue";

    /** What a trip to GitHub is for. */
    public enum Purpose {
        /** The second step of a sign-in whose password passed, with a linked account. */
        SIGN_IN,
        /** A sign-in that must use a second step and has none: link the account and finish signing in. */
        SET_UP_AT_SIGN_IN,
        /** A signed-in administrator links an account (instead of OTP). */
        LINK,
        /** A signed-in administrator proves the linked account, then unlinks it. */
        UNLINK,
        /** ... then may set OTP up instead. */
        SWITCH_TO_OTP,
        /** ... then links another account. */
        RELINK;

        public boolean signingIn() {
            return this == SIGN_IN || this == SET_UP_AT_SIGN_IN;
        }
    }

    /** A trip under way: for {@code userId}. */
    public record Flow(String state, Purpose purpose, long userId, Instant started) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    // Fixed names: sessions are stored in the database and must survive renaming the class.
    static final String FLOW_ATTRIBUTE = "javaboard.github.FLOW";
    static final String OTP_SWITCH_ATTRIBUTE = "javaboard.github.OTP_SWITCH";

    private final SecureRandom random = new SecureRandom();
    private final GithubAccounts accounts;
    private final AdminAccess access;

    public GithubFlows(GithubAccounts accounts, AdminAccess access) {
        this.accounts = accounts;
        this.access = access;
    }

    /**
     * Starts a trip for {@code userId}: the page that moves on to GitHub. Not a redirect, because CSP
     * {@code form-action 'self'} also covers where a form's redirects end, so the browser would stay where it is.
     */
    public String start(HttpServletRequest request, Purpose purpose, long userId, Model model) {
        var bytes = new byte[24];
        random.nextBytes(bytes);
        var state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        request.getSession().setAttribute(FLOW_ATTRIBUTE, new Flow(state, purpose, userId, Instant.now()));
        boolean choose = purpose == Purpose.LINK || purpose == Purpose.RELINK || purpose == Purpose.SET_UP_AT_SIGN_IN;
        model.addAttribute("githubStart", accounts.authorizeUrl(callback(request), state, choose));
        return VIEW;
    }

    /** The trip this browser started, when {@code state} is its own and it is recent; it can be finished only once. */
    public Optional<Flow> finish(HttpServletRequest request, String state) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(FLOW_ATTRIBUTE) instanceof Flow flow)) {
            return Optional.empty();
        }
        session.removeAttribute(FLOW_ATTRIBUTE);
        if (state == null || !java.security.MessageDigest.isEqual(state.getBytes(), flow.state().getBytes())
                || flow.started().plus(Duration.ofMinutes(MINUTES)).isBefore(Instant.now())) {
            return Optional.empty();
        }
        return Optional.of(flow);
    }

    /** The address GitHub sends the browser back to (absolute, with the secret admin path). */
    public String callback(HttpServletRequest request) {
        return ServletUriComponentsBuilder.fromContextPath(request).path(access.prefix() + CALLBACK).build().toUriString();
    }

    /** After proving the linked account: the administrator may set OTP up instead for a few minutes. */
    public void allowOtpSwitch(HttpServletRequest request, long userId) {
        request.getSession().setAttribute(OTP_SWITCH_ATTRIBUTE, new Flow("", Purpose.SWITCH_TO_OTP, userId, Instant.now()));
    }

    public boolean otpSwitchAllowed(HttpServletRequest request, long userId) {
        var session = request.getSession(false);
        return session != null && session.getAttribute(OTP_SWITCH_ATTRIBUTE) instanceof Flow flow && flow.userId() == userId
                && flow.started().plus(Duration.ofMinutes(MINUTES)).isAfter(Instant.now());
    }

    public void endOtpSwitch(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(OTP_SWITCH_ATTRIBUTE);
        }
    }
}
