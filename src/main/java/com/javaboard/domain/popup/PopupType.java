package com.javaboard.domain.popup;

/**
 * How a popup opens: its own browser window, a layer over the page (also the fallback for blocked windows and phones),
 * or a bar across the top of the site that pushes the page down (size and position are not used).
 */
public enum PopupType {
    WINDOW("새 창"),
    LAYER("화면 안에 뜨는 창"),
    TOP_BAR("사이트 맨 위 띠");

    private final String label;

    PopupType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
