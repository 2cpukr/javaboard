package com.javaboard.domain.report;

/** What a report is about ({@code board_reports.target_type}, CHECK constraint, last in V172). */
public enum ReportTarget {
    ARTICLE("게시글"), COMMENT("댓글"), MESSAGE("쪽지"), VOTE("오늘의 한 표");

    private final String label;

    ReportTarget(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
