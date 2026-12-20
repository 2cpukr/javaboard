package com.javaboard.dto.report;

import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;

import java.time.Instant;

/** One report the member made, as read for 마이페이지 "신고 내역" (no detail text, no reporter, no handler). */
public record MyReportRow(ReportTarget targetType, String targetSummary, String reason, ReportStatus status,
                          Instant createdAt, String boardCode, Long articleId, Long targetId) {
}
