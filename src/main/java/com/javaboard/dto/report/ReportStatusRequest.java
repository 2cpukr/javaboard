package com.javaboard.dto.report;

import com.javaboard.domain.report.ReportStatus;
import jakarta.validation.constraints.NotNull;

/**
 * A new status for a report ({@code PUT /api/admin/reports/{id}/status}); it goes to every report of the same post or
 * comment.
 *
 * @param status {@code OPEN}, {@code DONE}, {@code NO_ACTION} or {@code ON_HOLD}
 */
public record ReportStatusRequest(@NotNull ReportStatus status) {

    /** The answer: the status set and how many reports of the target it changed. */
    public record Saved(ReportStatus status, String statusLabel, int reports) {
    }
}
