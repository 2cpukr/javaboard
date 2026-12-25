package com.javaboard.security.app;

import com.javaboard.security.social.SocialProfile;
import com.javaboard.service.app.AppSettings;
import com.javaboard.service.app.AppSignInCodeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

import java.io.Serial;
import java.io.Serializable;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * An SNS sign-in the member app started in its browser ({@code GET /app/social/<provider>?challenge=...}). From the
 * provider's answer the browser goes straight to the app's address ({@code app.sign_in_callback}): with a one-time
 * {@code code} for a member ({@link AppSignInCodeService}), with a {@code signup} ticket for an SNS account that has no
 * member yet, which the app's own screen finishes ({@link AppSocialSignups}), or with {@code error=<reason>} when it
 * failed. The browser itself is not signed in. The mark lasts {@value #MINUTES} minutes in the browser's session.
 */
@Component
public class AppHandoff {

    public static final String START = "/app/social/";
    static final long MINUTES = 10;
    private static final String ATTRIBUTE = "javaboard.app.HANDOFF";
    private static final String LINK_ATTRIBUTE = "javaboard.app.LINK";

    record Started(String challenge, Instant expiresAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    private final AppSignInCodeService codes;
    private final AppSocialSignups signups;
    private final AppSettings settings;

    public AppHandoff(AppSignInCodeService codes, AppSocialSignups signups, AppSettings settings) {
        this.codes = codes;
        this.signups = signups;
        this.settings = settings;
    }

    /** Marks this browser's session: the SNS sign-in about to start belongs to the app. */
    public void start(HttpServletRequest request, String challenge) {
        request.getSession(true).setAttribute(ATTRIBUTE,
                new Started(challenge, Instant.now().plus(Duration.ofMinutes(MINUTES))));
    }

    /** Whether the SNS sign-in in this browser was started by the app (and has not run out). */
    public boolean active(HttpServletRequest request) {
        return started(request).isPresent();
    }

    /** The app address with a code for the member the app's SNS sign-in was for; ends the mark. */
    public String finish(HttpServletRequest request, Long userId) {
        return withParameter("code", codes.issue(userId, takeChallenge(request)));
    }

    /** The app address with a ticket for the SNS account, which the app signs up or links; ends the mark. */
    public String signUp(HttpServletRequest request, SocialProfile profile) {
        return withParameter("signup", signups.keep(profile, takeChallenge(request)));
    }

    /**
     * Where a failed sign-in goes instead of {@code webTarget} (the login page with its reason, such as
     * {@code /login?error=social}): for the app's sign-in, the app address with the same reason, which ends the mark;
     * otherwise {@code webTarget} itself.
     */
    public String route(HttpServletRequest request, String webTarget) {
        if (!active(request)) {
            return webTarget;
        }
        clear(request);
        return withParameter("error", webTarget.substring(webTarget.indexOf("error=") + "error=".length()));
    }

    /**
     * Marks this browser's session: the SNS link about to start was asked for by the app
     * ({@code /app/social/<provider>/link}); it ends at the app's address, not the member's web page.
     */
    public void startLink(HttpServletRequest request) {
        request.getSession(true).setAttribute(LINK_ATTRIBUTE, Instant.now().plus(Duration.ofMinutes(MINUTES)));
    }

    /** Whether the SNS link in this browser was asked for by the app (and has not run out). */
    public boolean linking(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(LINK_ATTRIBUTE) instanceof Instant expires
                && Instant.now().isBefore(expires);
    }

    /**
     * Where an app's SNS link ends instead of {@code webTarget} (the member's page with {@code ?linked} or
     * {@code ?socialError=<reason>}): the app address with {@code linked=true} or {@code error=<reason>}; ends the mark.
     */
    public String routeLink(HttpServletRequest request, String webTarget) {
        var session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(LINK_ATTRIBUTE);
        }
        int error = webTarget.indexOf("socialError=");
        return error < 0 ? withParameter("linked", "true")
                : withParameter("error", webTarget.substring(error + "socialError=".length()).split("&")[0]);
    }

    private String withParameter(String name, String value) {
        return settings.current().signInCallback() + "?" + name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private Optional<Started> started(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(ATTRIBUTE) instanceof Started started
                && Instant.now().isBefore(started.expiresAt()) ? Optional.of(started) : Optional.empty();
    }

    private String takeChallenge(HttpServletRequest request) {
        var challenge = started(request).orElseThrow().challenge();
        clear(request);
        return challenge;
    }

    private static void clear(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(ATTRIBUTE);
        }
    }
}
