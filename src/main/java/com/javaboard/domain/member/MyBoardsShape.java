package com.javaboard.domain.member;

/**
 * How a wide screen shows the boards a member picked as 내 게시판 (user decision 2026-12-30: each member chooses, {@link #TOP}
 * until then). A phone has one shape whatever is chosen here: only those boards in the row of names, every board in the menu.
 */
public enum MyBoardsShape {

    /** A group over the menu, which stays as it is. */
    TOP("맨 위에"),
    /** A group over the menu, whose own groups are folded under "전체 게시판". */
    FOLD("모은 것만"),
    /** One row of names over the page; the menu stays as it is. */
    ROW("위쪽 한 줄");

    private final String label;

    MyBoardsShape(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
