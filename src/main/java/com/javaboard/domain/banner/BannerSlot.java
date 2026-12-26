package com.javaboard.domain.banner;

import java.util.Arrays;
import java.util.Optional;

/**
 * The places on the site where banner groups can be shown. A slot is placed in a template with
 * {@code fragments/banner :: slot('<NAME>')}; a new slot is a constant here plus that one line.
 */
public enum BannerSlot {
    HOME_TOP("홈 상단", "첫 화면 맨 위", Page.HOME, true, true),
    /** A place in the home columns the administrator arranges: each group shows where its code is written. */
    HOME_COLUMN("첫 화면 칸", "첫 화면의 상자들 사이. 옆의 첫 화면에서 누르거나 사이트 설정 home.rows나 home.left·home.right에 banner:그룹코드를 적은 자리", Page.HOME, true, false),
    SIDEBAR_BOTTOM("사이드바 하단", "모든 화면 오른쪽 메뉴 아래", Page.EVERY, false, false),
    BOARD_TOP("게시판 상단", "게시판 목록과 글 보기의 맨 위(앱은 목록만)", Page.BOARD, true, true),
    /** On a post's page under its comments, before the last "목록" (out of the reader's way; one place only). */
    COMMENTS_BOTTOM("글 보기 댓글 아래", "글 보기의 댓글 다음, 맨 아래 목록 버튼 위", Page.POST, true, true),
    /** In the header of every page, on wider screens (fragments/header; a site's own header places them as it likes). */
    HEADER_SMALL("머리글 작은 배너", "모든 화면 머리글의 작은 칸", Page.EVERY, false, false),
    HEADER_LARGE("머리글 큰 배너", "모든 화면 머리글의 큰 칸", Page.EVERY, false, false);

    /** The page that shows a slot, for the banner form's preview. */
    public enum Page { EVERY, HOME, BOARD, POST }

    private final String label;
    private final String where;
    private final Page page;
    private final boolean onPhones;
    private final boolean inApp;

    /** {@code onPhones}: the site shows it at a phone's width; {@code inApp}: the member app draws it. Computers show all. */
    BannerSlot(String label, String where, Page page, boolean onPhones, boolean inApp) {
        this.label = label;
        this.where = where;
        this.page = page;
        this.onPhones = onPhones;
        this.inApp = inApp;
    }

    public Page page() {
        return page;
    }

    /** Whether the site shows the slot on a phone too (site.css and fragments/header hide the others there). */
    public boolean onPhones() {
        return onPhones;
    }

    /** Whether the member app has the slot (javaboard-flutter, {@code SiteBanners(slot: ...)}). */
    public boolean inApp() {
        return inApp;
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
}
