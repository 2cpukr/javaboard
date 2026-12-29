package com.javaboard.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.Optional;

/**
 * Tells a browser opening a page from a script or an app calling: the first is shown the error page
 * ({@code controller/site/ErrorViews}), the others get the problem as JSON.
 */
public final class PageErrors {

    private static final String SAID_ATTRIBUTE = PageErrors.class.getName() + ".SAID";
    private static final String HELP_ATTRIBUTE = PageErrors.class.getName() + ".HELP";

    private PageErrors() {
    }

    /** Whether the request asks for a page: it names HTML (a script's {@code *}{@code /*} does not) and is not an API call. */
    public static boolean asksForPage(HttpServletRequest request) {
        var accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains(MediaType.TEXT_HTML_VALUE) && !request.getServletPath().startsWith("/api/");
    }

    /** Leaves {@code message}, written for people, for the error page of this request. */
    static void say(HttpServletRequest request, String message) {
        request.setAttribute(SAID_ATTRIBUTE, message);
    }

    /** {@link #say(HttpServletRequest, String)} with a smaller line under it; an empty one is left out. */
    public static void say(HttpServletRequest request, String message, String help) {
        say(request, message);
        request.setAttribute(HELP_ATTRIBUTE, help.isEmpty() ? null : help);
    }

    /** The line under {@link #said}, or {@code null}. */
    public static String help(HttpServletRequest request) {
        return (String) request.getAttribute(HELP_ATTRIBUTE);
    }

    /** What a refusal of this request said itself, if anything. */
    public static Optional<String> said(HttpServletRequest request) {
        return request.getAttribute(SAID_ATTRIBUTE) instanceof String message ? Optional.of(message) : Optional.empty();
    }
}
