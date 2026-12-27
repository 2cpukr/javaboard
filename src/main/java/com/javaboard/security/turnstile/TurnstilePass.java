package com.javaboard.security.turnstile;

import com.javaboard.domain.common.Sha256;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import java.time.Duration;
import java.time.Instant;

/**
 * The signed cookie {@value #COOKIE} that says this IP and browser passed the Turnstile check until a time: the expiry
 * and an HMAC-SHA256 (keyed with the Turnstile secret key) of the expiry and the SHA-256 of IP + User-Agent. Nothing
 * else is kept, on the server or in the cookie. Another IP or browser, an expired one, or a new secret key needs the
 * check again. A {@link Level#LIMITED} pass ({@code until.L.signature}, the mark signed too) is given when Cloudflare
 * could not answer: it lasts only minutes and places that do not let visitors through then do not take it.
 */
public final class TurnstilePass {

    public static final String COOKIE = "JB_HUMAN";
    private static final String LIMITED_MARK = "L";

    /** What the visitor's cookie proves: nothing, a pass given while Cloudflare was unavailable, or a real pass. */
    public enum Level { NONE, LIMITED, FULL }

    private TurnstilePass() {
    }

    /** A real pass, after Cloudflare said the visitor passed. */
    public static void issue(HttpServletRequest request, HttpServletResponse response, String secretKey, int hours) {
        issue(request, response, secretKey, Duration.ofHours(hours), false);
    }

    /** A short pass given while Cloudflare could not answer ({@link Level#LIMITED}). */
    public static void issueLimited(HttpServletRequest request, HttpServletResponse response, String secretKey, int minutes) {
        issue(request, response, secretKey, Duration.ofMinutes(minutes), true);
    }

    private static void issue(HttpServletRequest request, HttpServletResponse response, String secretKey, Duration lasting,
                              boolean limited) {
        long until = Instant.now().plus(lasting).getEpochSecond();
        var mark = limited ? LIMITED_MARK + "." : "";
        var cookie = ResponseCookie.from(COOKIE, until + "." + mark + signature(secretKey, until, limited, request))
                .path("/").maxAge(lasting).httpOnly(true).secure(request.isSecure()).sameSite("Lax").build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /** Whether the visitor has a real pass ({@link Level#FULL}). */
    public static boolean valid(HttpServletRequest request, String secretKey) {
        return level(request, secretKey) == Level.FULL;
    }

    /** The best pass among the visitor's cookies. */
    public static Level level(HttpServletRequest request, String secretKey) {
        var best = Level.NONE;
        if (request.getCookies() != null) {
            for (var cookie : request.getCookies()) {
                if (COOKIE.equals(cookie.getName())) {
                    var level = level(cookie.getValue(), secretKey, request);
                    best = level.compareTo(best) > 0 ? level : best;
                }
            }
        }
        return best;
    }

    private static Level level(String value, String secretKey, HttpServletRequest request) {
        var parts = value == null ? new String[0] : value.split("\\.", -1);
        boolean limited = parts.length == 3 && LIMITED_MARK.equals(parts[1]);
        if (parts.length != 2 && !limited) {
            return Level.NONE;
        }
        try {
            long until = Long.parseLong(parts[0]);
            boolean good = until > Instant.now().getEpochSecond() && TurnstileSignature.same(
                    parts[parts.length - 1], signature(secretKey, until, limited, request));
            return !good ? Level.NONE : limited ? Level.LIMITED : Level.FULL;
        } catch (NumberFormatException e) {
            return Level.NONE;
        }
    }

    private static String signature(String secretKey, long until, boolean limited, HttpServletRequest request) {
        var visitor = Sha256.hex(request.getRemoteAddr() + "\n" + String.valueOf(request.getHeader(HttpHeaders.USER_AGENT)));
        return TurnstileSignature.of(secretKey, until + "|" + (limited ? LIMITED_MARK + "|" : "") + visitor);
    }
}
