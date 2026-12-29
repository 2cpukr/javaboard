package com.javaboard.security.turnstile;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.service.traffic.BusyTimes;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collection;

/**
 * Who must pass the Cloudflare Turnstile check first: a request to a place administrators chose
 * ({@link TurnstileSettings#places()}) from an IP and browser without a valid pass ({@link TurnstilePass}) is sent to
 * {@value #CHALLENGE} and back. Templates reach it as {@code @humanCheck}. Page requests are checked by
 * {@link TurnstileInterceptor}, sign-in form posts by {@link #loginFilter}.
 * <p>
 * A place that does not let visitors through while Cloudflare cannot answer ({@link TurnstileSettings#failOpenPlaces()})
 * is <em>strict</em>: it takes only a real pass, and the check page sent there with {@code strict=1} asks the visitor to
 * try again later instead of giving the short pass.
 */
@Component("humanCheck")
public class TurnstileGate {

    public static final String CHALLENGE = "/challenge";
    /** How long first visits stay checked after the site was last busy ({@link TurnstileSettings#siteWhenBusy()}). */
    static final Duration AFTER_BUSY = Duration.ofMinutes(10);

    private final TurnstileSettings settings;
    private final TurnstileVerifier verifier;
    private final SecurityFailureAuditor audit;
    private final BusyTimes busyTimes;

    public TurnstileGate(TurnstileSettings settings, TurnstileVerifier verifier, SecurityFailureAuditor audit,
                         BusyTimes busyTimes) {
        this.settings = settings;
        this.verifier = verifier;
        this.audit = audit;
        this.busyTimes = busyTimes;
    }

    public boolean active() {
        return settings.active();
    }

    /** Whether the check is on for the place (active and chosen). */
    public boolean checks(TurnstilePlace place) {
        return settings.active() && settings.places().contains(place);
    }

    /**
     * Whether this request for a site page is checked as a first visit: everyone's when administrators chose
     * {@link TurnstilePlace#SITE_ALL}; otherwise only visitors' (who is signed in goes on undisturbed), always with
     * {@link TurnstilePlace#SITE}, or while the site is busy or was within {@link #AFTER_BUSY}.
     */
    boolean checksFirstVisit(HttpServletRequest request) {
        return checks(TurnstilePlace.SITE_ALL) || request.getUserPrincipal() == null
                && (checks(TurnstilePlace.SITE)
                || settings.active() && settings.siteWhenBusy() && busyTimes.busyWithin(AFTER_BUSY));
    }

    /** Whether the place takes only a real pass (it does not let visitors through while Cloudflare cannot answer). */
    public boolean strict(TurnstilePlace place) {
        return !settings.failOpenPlaces().contains(place);
    }

    /** Whether any of the places is strict. */
    public boolean strict(Collection<TurnstilePlace> places) {
        return places.stream().anyMatch(this::strict);
    }

    /** Whether the visitor may go on: a real pass, or for a place that is not strict also the short pass. */
    public boolean passed(HttpServletRequest request, boolean strict) {
        if (!settings.active()) {
            return true;
        }
        var level = TurnstilePass.level(request, settings.secretKey());
        return level == TurnstilePass.Level.FULL || !strict && level == TurnstilePass.Level.LIMITED;
    }

    /** For templates: whether the current visitor would be sent to the check for this place (e.g. "WRITE"). */
    public boolean required(String place) {
        var request = currentRequest();
        var chosen = TurnstilePlace.valueOf(place);
        return request != null && checks(chosen) && !passed(request, strict(chosen));
    }

    /** The check page for a strict place or not, coming back to {@code next} afterwards. */
    public static String challengeUrl(String next, boolean strict) {
        return CHALLENGE + "?next=" + URLEncoder.encode(safeNext(next), StandardCharsets.UTF_8) + (strict ? "&strict=1" : "");
    }

    /** A path on this site, or "/" for anything else (another host, {@code //host}, a backslash). */
    public static String safeNext(String next) {
        if (next == null || !next.startsWith("/") || next.startsWith("//") || next.contains("\\")
                || next.chars().anyMatch(c -> c < ' ')) {
            return "/";
        }
        return next;
    }

    /** Where to come back after the check of a request that was refused: the page itself, or for a form post the page it came from. */
    public static String returnPath(HttpServletRequest request) {
        if ("GET".equals(request.getMethod())) {
            var query = request.getQueryString();
            return request.getRequestURI() + (query == null ? "" : "?" + query);
        }
        var referer = request.getHeader(HttpHeaders.REFERER);
        try {
            if (referer != null) {
                var uri = URI.create(referer);
                if (request.getServerName().equalsIgnoreCase(uri.getHost())) {
                    return UriComponentsBuilder.fromUri(uri).scheme(null).host(null).port(-1).build().toUriString();
                }
            }
        } catch (IllegalArgumentException ignored) {
            // A malformed Referer: back to the home page.
        }
        return "/";
    }

    /** What came of a token from the check page. */
    public enum Outcome {
        /** A pass cookie was given (a real one, or the short one while Cloudflare could not answer). */
        PASSED,
        /** Cloudflare refused the token; ask again. */
        REFUSED,
        /** Cloudflare could not answer and the place is strict; try again later. */
        UNAVAILABLE
    }

    /**
     * Checks a token from the check page. Passed gives a pass cookie; refused is recorded and the visitor is asked
     * again. When Cloudflare cannot answer it is recorded, and the visitor gets the short pass, or for a strict place
     * nothing (try again later).
     */
    public Outcome pass(HttpServletRequest request, HttpServletResponse response, String token, boolean strict) {
        var result = verifier.verify(settings.secretKey(), token, request.getRemoteAddr());
        if (result == TurnstileVerifier.Result.FAILED) {
            recordFailure(AuditAction.TURNSTILE_FAILURE, "turnstile=failed", request);
            return Outcome.REFUSED;
        }
        if (result == TurnstileVerifier.Result.UNAVAILABLE) {
            recordFailure(AuditAction.TURNSTILE_UNAVAILABLE, strict ? "turnstile=unavailable,blocked"
                    : "turnstile=unavailable,limited", request);
            if (strict) {
                return Outcome.UNAVAILABLE;
            }
            TurnstilePass.issueLimited(request, response, settings.secretKey(), settings.failOpenMinutes());
            return Outcome.PASSED;
        }
        TurnstilePass.issue(request, response, settings.secretKey(), settings.passHours());
        return Outcome.PASSED;
    }

    private void recordFailure(AuditAction action, String detail, HttpServletRequest request) {
        audit.recordFailure(action, CHALLENGE, detail, request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }

    public String siteKey() {
        return settings.siteKey();
    }

    /**
     * Sends sign-in form posts of {@code place} without a pass to the check (back to {@code loginPage}); put in front of
     * the form login filter.
     */
    public OncePerRequestFilter loginFilter(TurnstilePlace place, String loginPage) {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return !"POST".equals(request.getMethod()) || !loginPage.equals(request.getServletPath());
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                if (checks(place) && !passed(request, strict(place))) {
                    response.sendRedirect(request.getContextPath() + challengeUrl(loginPage, strict(place)));
                    return;
                }
                chain.doFilter(request, response);
            }
        };
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;
    }
}
