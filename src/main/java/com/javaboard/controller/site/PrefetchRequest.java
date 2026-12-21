package com.javaboard.controller.site;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * A page the browser fetches before its visitor clicked ({@code Sec-Purpose: prefetch}, also {@code prefetch;prerender}):
 * the visitor may never look at it, so it must change nothing. A refused one is thrown away by the browser, which then
 * asks again normally when the link is clicked. Pages cannot send this header themselves (browsers reserve it).
 */
public final class PrefetchRequest {

    private PrefetchRequest() {
    }

    public static boolean is(HttpServletRequest request) {
        var purpose = request.getHeader("Sec-Purpose");
        return purpose != null && purpose.stripLeading().startsWith("prefetch");
    }

    /** Answers 503 without a page; for a controller method to return (it takes the response, so no view is drawn). */
    public static String refuse(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        return null;
    }
}
