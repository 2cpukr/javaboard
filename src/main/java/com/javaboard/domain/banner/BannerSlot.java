package com.javaboard.domain.banner;

/**
 * The places on the site where banner groups can be shown. A slot is placed in a template with
 * {@code fragments/banner :: slot('<NAME>')}; a new slot is a constant here plus that one line.
 */
public enum BannerSlot {
    HOME_TOP("홈 상단"),
    SIDEBAR_BOTTOM("사이드바 하단"),
    BOARD_TOP("게시판 상단"),
    /** On a post's page under its comments, before the previous/next links (out of the reader's way; one place only). */
    COMMENTS_BOTTOM("글 보기 댓글 아래"),
    /** Header banners beside the logo; the shipped header does not place them, a site's own header.html does. */
    HEADER_SMALL("머리글 작은 배너"),
    HEADER_LARGE("머리글 큰 배너");

    private final String label;

    BannerSlot(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
