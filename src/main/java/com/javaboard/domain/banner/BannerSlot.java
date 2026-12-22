package com.javaboard.domain.banner;

import java.util.Arrays;
import java.util.Optional;

/**
 * The places on the site where banner groups can be shown. A slot is placed in a template with
 * {@code fragments/banner :: slot('<NAME>')}; a new slot is a constant here plus that one line.
 */
public enum BannerSlot {
    HOME_TOP("홈 상단", "첫 화면 맨 위"),
    /** A place in the home columns the administrator arranges: each group shows where its code is written. */
    HOME_COLUMN("첫 화면 칸", "사이트 설정 home.left·home.right에 banner:그룹코드를 적은 자리"),
    SIDEBAR_BOTTOM("사이드바 하단", "모든 화면 오른쪽 메뉴 아래(휴대폰은 메뉴 안)"),
    BOARD_TOP("게시판 상단", "게시판 목록 위"),
    /** On a post's page under its comments, before the previous/next links (out of the reader's way; one place only). */
    COMMENTS_BOTTOM("글 보기 댓글 아래", "글 보기의 댓글 다음, 이전·다음 글 위"),
    /** Header banners beside the logo; the shipped header does not place them, a site's own header.html does. */
    HEADER_SMALL("머리글 작은 배너", "로고 옆 작은 칸"),
    HEADER_LARGE("머리글 큰 배너", "로고 옆 큰 칸");

    private final String label;
    private final String where;

    BannerSlot(String label, String where) {
        this.label = label;
        this.where = where;
    }

    public String label() {
        return label;
    }

    /** Where on the site the slot is, for the admin list of slots. */
    public String where() {
        return where;
    }

    /** The slot named {@code name}. */
    public static Optional<BannerSlot> of(String name) {
        return Arrays.stream(values()).filter(slot -> slot.name().equals(name)).findFirst();
    }

    /** Placed only by a site repository's own header ({@code fragments/header.html}), not by the shipped one. */
    public boolean siteHeaderOnly() {
        return this == HEADER_SMALL || this == HEADER_LARGE;
    }
}
