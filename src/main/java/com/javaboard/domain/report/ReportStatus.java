package com.javaboard.domain.report;

/** Where handling a report stands (V55 {@code board_reports.status}); new reports are {@link #OPEN}. */
public enum ReportStatus {
    OPEN("미처리"), DONE("처리 완료"), NO_ACTION("조치 불필요"), ON_HOLD("보류");

    private final String label;

    ReportStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
