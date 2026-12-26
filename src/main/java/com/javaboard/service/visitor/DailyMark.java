package com.javaboard.service.visitor;

import com.javaboard.config.StorageTimeZone;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Optional;

/**
 * A mark this server gives a browser (cookie {@value #COOKIE}) or the member app (header {@value #HEADER}) so that what
 * it reports is counted once a day by the server ({@code DailyCounter.countOnce}), not on the browser's word: banner and
 * popup statistics. It is today's date and a random number, signed: nothing about the visitor, no use after today, and
 * none that was not given here is taken. Who reports without one is given one and not counted, so calling an address
 * again and again without keeping the cookie counts nothing. A new mark can be asked for, which the site's request
 * limit counts ({@code WebRateLimit}).
 * <p>
 * The key is made at each start and belongs to this server: marks given before are replaced as if there were none.
 */
@Component
public class DailyMark {

    static final String COOKIE = "daily_mark";
    public static final String HEADER = "X-Daily-Mark";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StorageTimeZone storageTimeZone;
    private final SecretKeySpec key = new SecretKeySpec(random(32), "HmacSHA256");

    public DailyMark(StorageTimeZone storageTimeZone) {
        this.storageTimeZone = storageTimeZone;
    }

    /** Today's mark the request carries; empty without one, or with one of another day or not given by this server. */
    public Optional<String> of(HttpServletRequest request) {
        var sent = request.getHeader(HEADER);
        if (valid(sent)) {
            return Optional.of(sent);
        }
        if (request.getCookies() != null) {
            for (var cookie : request.getCookies()) {
                if (COOKIE.equals(cookie.getName()) && valid(cookie.getValue())) {
                    return Optional.of(cookie.getValue());
                }
            }
        }
        return Optional.empty();
    }

    /** Gives a new mark with the answer: a cookie until midnight, and the header for the app. */
    public void give(HttpServletRequest request, HttpServletResponse response) {
        var now = ZonedDateTime.now(storageTimeZone.zone());
        var content = day(now.toLocalDate()) + "." + text(random(12));
        var mark = content + "." + signature(content);
        var midnight = now.toLocalDate().plusDays(1).atStartOfDay(storageTimeZone.zone());
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, mark).path("/")
                .maxAge(Duration.between(now, midnight).plusSeconds(1)).httpOnly(true).secure(request.isSecure())
                .sameSite("Lax").build().toString());
        if (AppPlatform.of(request).isPresent()) {
            response.setHeader(HEADER, mark);
        }
    }

    private boolean valid(String mark) {
        int end = mark == null || mark.length() > 100 ? -1 : mark.lastIndexOf('.');
        if (end < 0 || !mark.startsWith(day(LocalDate.now(storageTimeZone.zone())) + ".")) {
            return false;
        }
        return MessageDigest.isEqual(mark.substring(end + 1).getBytes(StandardCharsets.UTF_8),
                signature(mark.substring(0, end)).getBytes(StandardCharsets.UTF_8));
    }

    private static String day(LocalDate day) {
        return DateTimeFormatter.BASIC_ISO_DATE.format(day);
    }

    private String signature(String content) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return text(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is always available", e);
        }
    }

    private static byte[] random(int length) {
        var bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static String text(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
