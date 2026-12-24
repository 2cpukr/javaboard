package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

import java.net.URI;
import java.util.Optional;

/** The page of this site the browser was on when it sent a request, from the Referer: signing in and out come back to it. */
final class PageBefore {

    private static final int MAX_LENGTH = 2000;

    private PageBefore() {
    }

    /** Its path with the query, without the context path; empty for another site, or when the browser does not say. */
    static Optional<String> of(HttpServletRequest request) {
        var referer = request.getHeader(HttpHeaders.REFERER);
        if (referer == null || referer.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        try {
            var uri = URI.create(referer);
            if (uri.getHost() == null || !uri.getHost().equalsIgnoreCase(request.getServerName())
                    || uri.getRawPath() == null || !uri.getRawPath().startsWith(request.getContextPath() + "/")) {
                return Optional.empty();
            }
            var path = uri.getRawPath().substring(request.getContextPath().length());
            return Optional.of(uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery())
                    .filter(LandingPageSuccessHandler::sitePath);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
