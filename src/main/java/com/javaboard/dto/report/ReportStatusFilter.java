package com.javaboard.dto.report;

import com.javaboard.domain.report.ReportStatus;

import java.util.Locale;

/**
 * Which reports a list shows ({@code ?status=}): one {@link ReportStatus} ({@code open}, {@code done},
 * {@code no_action}, {@code on_hold}) or {@code all}; nothing or anything else is {@code open}, the reports nobody has
 * handled yet.
 *
 * @param status the status shown, or {@code null} for all
 */
public record ReportStatusFilter(ReportStatus status) {

    public static final String ALL = "all";

    public static ReportStatusFilter of(String value) {
        if (ALL.equalsIgnoreCase(value)) {
            return new ReportStatusFilter(null);
        }
        for (var status : ReportStatus.values()) {
            if (status.name().equalsIgnoreCase(value)) {
                return new ReportStatusFilter(status);
            }
        }
        return new ReportStatusFilter(ReportStatus.OPEN);
    }

    /** The value in the address ({@code all} or the status in lower case). */
    public String code() {
        return status == null ? ALL : status.name().toLowerCase(Locale.ROOT);
    }

    /** The query string of a page of this list ({@code fragments/board :: pagination}). */
    public String link(int page) {
        return "?status=" + code() + (page > 1 ? "&page=" + page : "");
    }

    public boolean shows(ReportStatus other) {
        return status == other;
    }
}
