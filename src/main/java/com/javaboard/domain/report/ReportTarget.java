package com.javaboard.domain.report;

/** What a report is about ({@code board_reports.target_type}, CHECK constraint in V17, MESSAGE since V75). */
public enum ReportTarget {
    ARTICLE("게시글"), COMMENT("댓글"), MESSAGE("쪽지");

    private final String label;

    ReportTarget(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
