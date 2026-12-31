package com.javaboard.service.report;

import com.javaboard.domain.report.ReportTarget;

/** One kind of thing the AI closes as secret with its report: posts, comments. */
interface AiHold {

    ReportTarget target();

    /** {@code memberId} decided that nothing is wrong with what was reported: closed for it, it is open again. */
    void cleared(Long id, Long memberId);
}
