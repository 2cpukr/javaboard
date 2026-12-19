package com.javaboard.domain.marketing;

/** Who a marketing mailing is for, among the members who receive marketing by its way: everyone, a level and up, or a group. */
public enum MarketingAudience {
    ALL("전체"),
    LEVEL("회원 레벨"),
    GROUP("회원 그룹");

    private final String label;

    MarketingAudience(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
