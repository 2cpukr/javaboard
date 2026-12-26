package com.javaboard.service.common;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Links administrators give things on the site (banners, popups): absolute http(s) addresses only. */
public final class LinkUrls {

    /** An address as people write it, from its host on: {@code www.example.com/event}. */
    private static final Pattern WITHOUT_SCHEME = Pattern.compile("[\\p{Alnum}-]+(\\.[\\p{Alnum}-]+)*\\.\\p{Alpha}{2,}(:\\d+)?([/?#].*)?");

    private LinkUrls() {
    }

    /**
     * An absolute http or https address with a host (no javascript: or relative links), {@code https://} put before one
     * written without it; null stays null.
     */
    public static String checked(String link) {
        if (link == null) {
            return null;
        }
        var address = WITHOUT_SCHEME.matcher(link).matches() ? "https://" + link : link;
        try {
            var uri = new URI(address);
            var scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null) {
                return address;
            }
        } catch (URISyntaxException invalid) {
            // Refused below.
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "linkUrl",
                "링크 주소를 https://www.example.com처럼 적어 주세요.");
    }
}
