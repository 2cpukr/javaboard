package com.javaboard.security.otp;

import com.javaboard.security.AccountKind;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.LandingPageSuccessHandler;
import com.javaboard.security.LastLoginSuccessHandler;
import com.javaboard.security.LoginAttemptLimiter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * The OTP step between the password and being signed in. When {@link OtpPolicy#asksFor} the account, the form login's
 * success leaves the browser signed out, keeps the passed sign-in in the session for {@value #MINUTES} minutes and sends
 * it to the kind's OTP page; only a right code there signs it in ({@link #complete}), with a new session id and the
 * usual last-login record and audit. Until then every page treats the browser as a visitor.
 */
@Component
public class OtpSignIn {

    // Fixed names: sessions are stored in the database and must survive renaming the class.
    static final String PENDING_ATTRIBUTE = "javaboard.otp.PENDING";
    public static final int MINUTES = 5;

    /** A sign-in whose password passed, waiting for its OTP code. */
    public record Pending(Authentication authentication, AccountKind kind, Instant started, int failures)
            implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        public DatabaseUserPrincipal principal() {
            return (DatabaseUserPrincipal) authentication.getPrincipal();
        }

        Pending failed() {
            return new Pending(authentication, kind, started, failures + 1);
        }
    }

    private final OtpPolicy policy;
    private final LoginAttemptLimiter limiter;
    private final Map<AccountKind, AuthenticationSuccessHandler> completions = new EnumMap<>(AccountKind.class);
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();
    private final SecurityContextHolderStrategy holder = SecurityContextHolder.getContextHolderStrategy();

    public OtpSignIn(OtpPolicy policy, LoginAttemptLimiter limiter) {
        this.policy = policy;
        this.limiter = limiter;
    }

    /**
     * Puts the OTP step in front of {@code completion} (what a finished sign-in of {@code kind} does), which runs at
     * once for accounts that need no OTP and after the code for the others.
     */
    public AuthenticationSuccessHandler gate(AccountKind kind, AuthenticationSuccessHandler completion) {
        completions.put(kind, completion);
        return (request, response, authentication) -> {
            if (!(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) || !policy.asksFor(principal)) {
                completion.onAuthenticationSuccess(request, response, authentication);
                return;
            }
            request.getSession().setAttribute(PENDING_ATTRIBUTE, new Pending(authentication, kind, Instant.now(), 0));
            signOut(request, response);
            response.sendRedirect(request.getContextPath() + kind.otpPage());
        };
    }

    /** The sign-in waiting for its code in this browser, if it has not expired. */
    public Optional<Pending> pending(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(PENDING_ATTRIBUTE) instanceof Pending pending)) {
            return Optional.empty();
        }
        if (pending.started().plus(Duration.ofMinutes(MINUTES)).isBefore(Instant.now())) {
            session.removeAttribute(PENDING_ATTRIBUTE);
            return Optional.empty();
        }
        return Optional.of(pending);
    }

    /** Counts a wrong code; the number of wrong codes so far. */
    public int failed(HttpServletRequest request, Pending pending) {
        var failed = pending.failed();
        request.getSession().setAttribute(PENDING_ATTRIBUTE, failed);
        return failed.failures();
    }

    /** Forgets the waiting sign-in (too many wrong codes, a lock). */
    public void drop(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(PENDING_ATTRIBUTE);
        }
    }

    /**
     * Lets this request act as the waiting account (not saved in the session), so setting OTP up at sign-in is audited
     * as that administrator; {@link #complete} or {@link #stopActing} follows.
     */
    public void actAs(Pending pending) {
        var context = holder.createEmptyContext();
        context.setAuthentication(pending.authentication());
        holder.setContext(context);
    }

    public void stopActing() {
        holder.clearContext();
    }

    /**
     * Signs the waiting account in with a new session id and runs what a finished sign-in does, recording
     * {@code detail} with the sign-in and landing on {@code next} (empty: the kind's home page). Only now are the
     * account's failed sign-ins cleared: the password alone does not ({@link OtpPolicy#guards}).
     */
    public void complete(HttpServletRequest request, HttpServletResponse response, Pending pending, String detail,
                         Optional<String> next) throws IOException, ServletException {
        drop(request);
        limiter.recordSuccess(pending.authentication().getName(), request.getRemoteAddr());
        request.changeSessionId();
        var context = holder.createEmptyContext();
        context.setAuthentication(pending.authentication());
        holder.setContext(context);
        contextRepository.saveContext(context, request, response);
        request.setAttribute(LastLoginSuccessHandler.DETAIL_ATTRIBUTE, detail);
        next.ifPresent(page -> request.setAttribute(LandingPageSuccessHandler.NEXT_ATTRIBUTE, page));
        completions.get(pending.kind()).onAuthenticationSuccess(request, response, pending.authentication());
    }

    private void signOut(HttpServletRequest request, HttpServletResponse response) {
        var empty = holder.createEmptyContext();
        holder.setContext(empty);
        contextRepository.saveContext(empty, request, response);
    }
}
