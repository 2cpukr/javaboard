package com.javaboard.security.app;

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
 * An SNS sign-in the member app started in its browser ({@code GET /app/social/<provider>?challenge=...}). The web
 * steps stay the same (the provider, then the sign-up or link page when needed), but where they would end on a web
 * page the browser goes to the app's address instead ({@code app.sign_in_callback}): with a one-time code when the
 * member is signed in ({@link AppSignInCodeService}), or with {@code error=<reason>} when it failed or was cancelled.
 * The browser itself is not signed in. The mark lasts {@value #MINUTES} minutes in the browser's session.
 */
@Component
public class AppHandoff {

    public static final String START = "/app/social/";
    static final long MINUTES = 10;
    static final String CANCELLED = "cancelled";
    private static final String ATTRIBUTE = "javaboard.app.HANDOFF";
    private static final String LINK_ATTRIBUTE = "javaboard.app.LINK";

    record Started(String challenge, Instant expiresAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    private final AppSignInCodeService codes;
    private final AppSettings settings;

    public AppHandoff(AppSignInCodeService codes, AppSettings settings) {
        this.codes = codes;
        this.settings = settings;
    }

    /** Marks this browser's session: the SNS sign-in about to start belongs to the app. */
    public void start(HttpServletRequest request, String challenge) {
        request.getSession(true).setAttribute(ATTRIBUTE,
                new Started(challenge, Instant.now().plus(Duration.ofMinutes(MINUTES))));
    }

    /**
     * Keeps the app's mark at least {@code wait} longer, while the SNS account waits for the sign-up or link page
     * ({@code SocialSignupWait}), so a slow sign-up still ends in the app. Nothing when the app did not start it.
     */
    public void keep(HttpServletRequest request, Duration wait) {
        started(request).filter(started -> started.expiresAt().isBefore(Instant.now().plus(wait)))
                .ifPresent(started -> request.getSession().setAttribute(ATTRIBUTE,
                        new Started(started.challenge(), Instant.now().plus(wait))));
    }

    /** Whether the SNS sign-in in this browser was started by the app (and has not run out). */
    public boolean active(HttpServletRequest request) {
        return started(request).isPresent();
    }

    /** The app address with a code for the member who just finished the app's SNS sign-in; ends the mark. */
    public String finish(HttpServletRequest request, Long userId) {
        var started = started(request).orElseThrow();
        clear(request);
        return withParameter("code", codes.issue(userId, started.challenge()));
    }

    /**
     * Where to go instead of {@code webTarget} (a web address such as {@code /login?error=social}): for the app's
     * sign-in, the app address with the reason ({@code error=social}, or {@code cancelled} when there is none), which
     * ends the mark; otherwise {@code webTarget} itself.
     */
    public String route(HttpServletRequest request, String webTarget) {
        if (!active(request)) {
            return webTarget;
        }
        clear(request);
        int error = webTarget.indexOf("error=");
        return withParameter("error", error < 0 ? CANCELLED : webTarget.substring(error + "error=".length()).split("&")[0]);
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

    private static void clear(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(ATTRIBUTE);
        }
    }
}
