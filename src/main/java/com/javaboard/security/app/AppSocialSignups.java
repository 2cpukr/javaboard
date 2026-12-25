package com.javaboard.security.app;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.security.social.SocialSignupWait;
import com.javaboard.service.app.AppSignInCodeService;
import org.springframework.http.HttpStatus;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.stereotype.Component;

import java.io.Serial;
import java.io.Serializable;
import java.time.Duration;

/**
 * SNS accounts that no member has yet, while the app's own screen asks for the rest of the sign-up (or for the password
 * of the account with the same email). The app's browser only goes to the provider and back: a page of the site in
 * between could not lead to the app, because CSP {@code form-action} stops a form from ending at another address.
 * <p>
 * An account waits where the web's does ({@code SocialSession}): in the session store, for the administrator's
 * {@link SocialSignupWait}, but in a session of its own that no browser has. The app gets the id as its ticket
 * ({@link AppHandoff#signUp}), and only together with the verifier behind the challenge it started with (PKCE) does a
 * ticket give the account, so one caught by another app is worth nothing.
 */
@Component
public class AppSocialSignups {

    private static final String ATTRIBUTE = "javaboard.app.SOCIAL_SIGNUP";

    private record Waiting(SocialProfile profile, String challenge) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    private final SessionRepository<? extends Session> sessions;
    private final SocialSignupWait wait;

    public AppSocialSignups(SessionRepository<? extends Session> sessions, SocialSignupWait wait) {
        this.sessions = sessions;
        this.wait = wait;
    }

    /** Keeps the account for the app that started with {@code challenge}; returns its ticket. */
    String keep(SocialProfile profile, String challenge) {
        return keep(sessions, new Waiting(profile, challenge), wait.duration());
    }

    // Generic, as the store saves only sessions of its own class.
    private static <S extends Session> String keep(SessionRepository<S> sessions, Waiting waiting, Duration wait) {
        var session = sessions.createSession();
        session.setMaxInactiveInterval(wait);
        session.setAttribute(ATTRIBUTE, waiting);
        sessions.save(session);
        return session.getId();
    }

    /** The account a ticket stands for; 401 when it has run out, is over, or the verifier is not the app's that started. */
    public SocialProfile account(String ticket, String verifier) {
        var session = ticket == null ? null : sessions.findById(ticket);
        if (session != null && session.getAttribute(ATTRIBUTE) instanceof Waiting waiting
                && AppSignInCodeService.matches(verifier, waiting.challenge())) {
            return waiting.profile();
        }
        throw new BusinessException(HttpStatus.UNAUTHORIZED, AppSignInCodeService.INVALID);
    }

    /** The account has its member now. */
    public void finish(String ticket) {
        sessions.deleteById(ticket);
    }
}
