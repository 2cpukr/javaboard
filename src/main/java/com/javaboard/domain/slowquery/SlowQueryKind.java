package com.javaboard.domain.slowquery;

/** Why a statement is in the slow query records. */
public enum SlowQueryKind {

    /** Cancelled by the database: it ran longer than the statement time limit. */
    STATEMENT_TIMEOUT("취소됨", "쿼리 시간 초과", true),
    /** Cancelled by the database: it waited for a lock longer than the lock wait limit. */
    LOCK_TIMEOUT("취소됨", "잠금 대기 초과", true),
    /** Finished, but took longer than the slow query threshold. */
    SLOW("느림", null, false);

    private final String label;
    private final String detail;
    private final boolean cancelled;

    SlowQueryKind(String label, String detail, boolean cancelled) {
        this.label = label;
        this.detail = detail;
        this.cancelled = cancelled;
    }

    public String label() {
        return label;
    }

    /** What stopped a cancelled statement; null for a slow one. */
    public String detail() {
        return detail;
    }

    public boolean cancelled() {
        return cancelled;
    }
}
