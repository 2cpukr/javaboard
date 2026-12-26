package com.javaboard.domain.popup;

/** On which site pages a popup opens: the home page only, or every page of the site frame. */
public enum PopupPlacement {
    HOME("첫 화면"),
    ALL("모든 페이지");

    private final String label;

    PopupPlacement(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean shows(boolean home) {
        return this == ALL || home;
    }
}
