package com.javaboard.domain.board;

/**
 * How far a notice reaches beyond its own board ({@code articles.notice_scope}): the boards of its group (그룹 공지, by
 * the group's managers or administrators) or every board (전체 공지, by administrators).
 */
public enum NoticeScope {
    GROUP("그룹 공지"),
    SITE("전체 공지");

    private final String label;

    NoticeScope(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
