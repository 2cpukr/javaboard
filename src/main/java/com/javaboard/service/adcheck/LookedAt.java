package com.javaboard.service.adcheck;

import com.javaboard.domain.report.ReportTarget;

/** A post or a comment by its number, as the queue carries it: "12" for a post, "c12" for a comment. */
record LookedAt(ReportTarget target, Long id) {

    private static final String COMMENT = "c";

    static LookedAt article(Long id) {
        return new LookedAt(ReportTarget.ARTICLE, id);
    }

    static LookedAt comment(Long id) {
        return new LookedAt(ReportTarget.COMMENT, id);
    }

    static LookedAt of(String payload) {
        return payload.startsWith(COMMENT) ? comment(Long.valueOf(payload.substring(COMMENT.length())))
                : article(Long.valueOf(payload));
    }

    String payload() {
        return (target == ReportTarget.COMMENT ? COMMENT : "") + id;
    }
}
