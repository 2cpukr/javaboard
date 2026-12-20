package com.javaboard.dto.report;

import com.javaboard.domain.report.ReportTarget;

import java.util.List;

/**
 * What the report page shows about the post or comment being reported.
 *
 * @param commentId the comment reported, or {@code null} for the post
 * @param summary   the start of its title or text
 * @param reasons   the reasons offered, without "기타"
 * @param reported  the member has reported it already
 * @param refused   the member may not report now ({@code ReportLimits}; never why or until when)
 */
public record ReportTargetView(ReportTarget type, Long articleId, Long commentId, String summary, List<String> reasons,
                               boolean reported, boolean refused) {
}
