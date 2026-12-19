package com.javaboard.domain.marketing;

/**
 * Where a marketing mailing is: waiting for its time, being sent, sent to everyone, canceled by an administrator
 * before it started, or stopped because the site no longer asks for marketing consent ({@code policy.marketing.enabled}).
 */
public enum MarketingStatus {
    SCHEDULED("예약"),
    SENDING("보내는 중"),
    DONE("완료"),
    CANCELED("취소"),
    STOPPED("중단");

    private final String label;

    MarketingStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Whether nothing more will be sent (it may be deleted). */
    public boolean finished() {
        return this == DONE || this == CANCELED || this == STOPPED;
    }
}
