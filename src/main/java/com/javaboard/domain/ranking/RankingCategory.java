package com.javaboard.domain.ranking;

/** What members are ranked by (회원 순위), with the unit the page shows. */
public enum RankingCategory {
    POINTS("포인트", "점"), ARTICLES("게시글", "개"), COMMENTS("댓글", "개");

    private final String label;
    private final String unit;

    RankingCategory(String label, String unit) {
        this.label = label;
        this.unit = unit;
    }

    public String label() {
        return label;
    }

    public String unit() {
        return unit;
    }
}
