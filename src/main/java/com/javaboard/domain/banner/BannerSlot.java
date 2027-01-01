package com.javaboard.domain.banner;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The places on the site where banner groups can be shown. A slot is placed in a template with
 * {@code fragments/banner :: slot('<NAME>')}; a new slot is a constant here plus that one line.
 */
public enum BannerSlot {
    HOME_TOP("첫 화면 맨 위", "첫 화면의 상자들 위", "", Page.HOME, true, true),
    /** A place in the home columns the administrator arranges: each group shows where its code is written. */
    HOME_COLUMN("첫 화면 상자 사이", "배너 그룹 수정 창의 첫 화면에서 고른 자리",
            "", Page.HOME, true, false),
    SIDEBAR_BOTTOM("사이드바 하단", "모든 화면 오른쪽 메뉴 아래", "", Page.EVERY, false, false),
    BOARD_TOP("게시판 목록 맨 위", "글 목록과 최근 게시글의 맨 위", "", Page.BOARD, true, true),
    ARTICLE_TOP("글 보기 맨 위", "글 보기의 제목 위", "", Page.POST, true, false),
    /** On a post's page under its comments, before the last "목록" (out of the reader's way; one place only). */
    COMMENTS_BOTTOM("글 보기 댓글 아래", "글 보기의 댓글 다음, 맨 아래 목록 버튼 위", "", Page.POST, true, true),
    /** In the header of every page, on wider screens (fragments/header; a site's own header places them as it likes). */
    HEADER_SMALL("머리글 작은 배너", "모든 화면 머리글의 작은 칸", "234×60px(선명하게는 468×120px)", Page.EVERY, false, false),
    HEADER_LARGE("머리글 큰 배너", "모든 화면 머리글의 큰 칸", "468×60px(선명하게는 936×120px)", Page.EVERY, false, false);

    /** The page that shows a slot, for the banner form's preview. */
    public enum Page { EVERY, HOME, BOARD, POST }

    private final String label;
    private final String where;
    private final String size;
    private final Page page;
    private final boolean onPhones;
    private final boolean inApp;

    /** {@code onPhones}: the site shows it at a phone's width; {@code inApp}: the member app draws it. Computers show all. */
    BannerSlot(String label, String where, String size, Page page, boolean onPhones, boolean inApp) {
        this.label = label;
        this.where = where;
        this.size = size;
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

    /** Whether a screen of this kind has the slot. */
    public boolean on(BannerScreen screen) {
        return switch (screen) {
            case PC -> true;
            case PHONE -> onPhones;
            case APP -> inApp;
        };
    }

    /**
     * Whether the slot is in view, or nearly, when its page opens on such a screen: its picture then comes with the page. In
     * a slot further down, or one the site does not show there, the picture is fetched only once it comes into view.
     */
    public boolean inViewAtFirst(BannerScreen screen) {
        return on(screen) && switch (this) {
            case HEADER_SMALL, HEADER_LARGE, HOME_TOP, BOARD_TOP, ARTICLE_TOP, SIDEBAR_BOTTOM -> true;
            case HOME_COLUMN -> screen == BannerScreen.PC;
            case COMMENTS_BOTTOM -> false;
        };
    }

    public List<BannerScreen> screens() {
        return Arrays.stream(BannerScreen.values()).filter(this::on).toList();
    }

    public String label() {
        return label;
    }

    /** Where on the site the slot is, for the admin list of slots. */
    public String where() {
        return where;
    }

    /** The fixed size of the slot's images, for whoever draws one; empty where an image takes the width of its place. */
    public String size() {
        return size;
    }

    /** Several places in a few words: the first one and how many more. */
    public static String brief(List<BannerSlot> slots) {
        return slots.isEmpty() ? "나올 곳 없음" : slots.getFirst().label + (slots.size() > 1 ? " 외 " + (slots.size() - 1) + "곳" : "");
    }

    /** The room an image gets there in a few words: the fixed size, or which column it is as wide as. */
    public String room() {
        return !size.isEmpty() ? size.replaceFirst("\\(.*", "") : this == SIDEBAR_BOTTOM ? "좁은 옆 칸" : "본문 너비";
    }

    /** The site's pages that show the slot; the app has it on {@link #page()} only. */
    public List<Page> pages() {
        return page == Page.EVERY ? List.of(Page.HOME, Page.BOARD, Page.POST) : List.of(page);
    }

    /** The slot named {@code name}. */
    public static Optional<BannerSlot> of(String name) {
        return Arrays.stream(values()).filter(slot -> slot.name().equals(name)).findFirst();
    }
}
