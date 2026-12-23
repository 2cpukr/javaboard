package com.javaboard.service.collection.visits;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The site a visitor came from, by its Referer: the host's name only ({@code google.com}), never the page's address or
 * what was searched.
 */
final class VisitSource {

    /** No Referer, or one that names no site. */
    static final String UNKNOWN = "";
    /** This site itself. */
    static final String HERE = "@here";
    /** Sites past the most kept apart for a collection in a day. */
    static final String REST = "@rest";

    private static final Pattern HOST = Pattern.compile("(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z][a-z0-9-]*[a-z0-9]");
    private static final int MAX_LENGTH = 80;

    private VisitSource() {
    }

    static String of(String referer, String siteAddress) {
        var host = host(referer);
        return !host.equals(UNKNOWN) && host.equals(host(siteAddress)) ? HERE : host;
    }

    /** The host without {@code www.}; {@link #UNKNOWN} for an IP address, an app or anything unreadable. */
    static String host(String address) {
        if (address == null || !address.startsWith("http://") && !address.startsWith("https://")) {
            return UNKNOWN;
        }
        try {
            // The query is cut first: many sites send characters there that no URI may have.
            var host = URI.create(address.replaceFirst("[?#].*", "")).getHost();
            var name = host == null ? "" : host.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
            return name.length() <= MAX_LENGTH && HOST.matcher(name).matches() ? name : UNKNOWN;
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }
}
