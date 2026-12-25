package com.javaboard.service.visitor;

import jakarta.servlet.http.HttpServletRequest;

/**
 * A site page an administrator's screen fetches to show behind a preview ({@value #HEADER}, sent by
 * {@code admin/popups-ui/popup-place.js}): nobody visits it, so it counts toward no visitors or browsers. Anyone may
 * send the header; like a robot's name it only leaves the sender out of the counts.
 */
public final class PreviewRequest {

    public static final String HEADER = "X-Javaboard-Preview";

    private PreviewRequest() {
    }

    public static boolean is(HttpServletRequest request) {
        return request.getHeader(HEADER) != null;
    }
}
