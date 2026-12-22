package com.javaboard.domain.board;

/** Whether a board's posts have a category ({@code boards.category_mode}, V119). */
public enum CategoryMode {
    /** No categories (the default). */
    OFF("안 씀"),
    /** Authors may pick one. */
    OPTIONAL("선택"),
    /** Authors must pick one (not for a notice). */
    REQUIRED("필수");

    private final String label;

    CategoryMode(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
