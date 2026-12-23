package com.javaboard.domain.collection;

/** How a collection (내 글 모음) lays out its posts. */
public enum CollectionStyle {

    TILES("사진 타일"),
    MAGAZINE("잡지형"),
    LIST("목록형");

    private final String label;

    CollectionStyle(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
