package com.javaboard.service.visitor;

import jakarta.servlet.http.HttpServletRequest;

/**
 * A site page an administrator's screen fetches to show behind a preview ({@value #HEADER}, sent by
 * {@code admin/common-ui/site-page.js}): nobody visits it, so it counts toward no visitors, browsers or views of a post,
 * and the page marks its places for banners. Its value {@value #PHONE} asks for the page as a phone gets it. Anyone
 * may send the header; it shows nothing more than the page itself and only leaves the sender out of the counts.
 */
public final class PreviewRequest {

    public static final String HEADER = "X-Javaboard-Preview";

    private static final String PHONE = "phone";

    private PreviewRequest() {
    }

    public static boolean is(HttpServletRequest request) {
        return request.getHeader(HEADER) != null;
    }

    /** Whether the preview shows a phone's page, whatever browser the administrator uses. */
    public static boolean phone(HttpServletRequest request) {
        return PHONE.equals(request.getHeader(HEADER));
    }
}
