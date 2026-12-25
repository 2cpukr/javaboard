package com.javaboard.service.errorlog;

import java.util.Arrays;
import java.util.Optional;

/**
 * The lists of client addresses on "오류 기록": what the requests were answered with and whether they were for the admin
 * area. A request is in one list only.
 */
public enum RefusedKind {

    NOT_FOUND("not-found", 404, false, "없는 주소 (404)", "없는 주소", "관리자 주소는 '관리자 404'에 있습니다."),
    FORBIDDEN("forbidden", 403, false, "권한 없음 (403)", "권한 없음",
            "로그인했지만 볼 수 없는 화면을 연 요청입니다. 관리자 주소는 '관리자 403'에 있습니다."),
    ADMIN_NOT_FOUND("admin-not-found", 404, true, "관리자 404", "관리자 없는 주소",
            "관리자 주소(/admin)로 왔지만 화면이 없거나, 허용하지 않은 곳에서 온 요청입니다."),
    ADMIN_FORBIDDEN("admin-forbidden", 403, true, "관리자 403", "관리자 권한 없음",
            "관리자가 아니거나 메뉴 권한이 없는데 관리자 화면을 연 요청입니다.");

    private final String view;
    private final int status;
    private final boolean adminArea;
    private final String tab;
    private final String title;
    private final String help;

    RefusedKind(String view, int status, boolean adminArea, String tab, String title, String help) {
        this.view = view;
        this.status = status;
        this.adminArea = adminArea;
        this.tab = tab;
        this.title = title;
        this.help = help;
    }

    /** The list {@code view} of the screen's address names; empty for the server errors. */
    public static Optional<RefusedKind> of(String view) {
        return Arrays.stream(values()).filter(kind -> kind.view.equals(view)).findFirst();
    }

    static RefusedKind of(int status, boolean adminArea) {
        return Arrays.stream(values()).filter(kind -> kind.status == status && kind.adminArea == adminArea)
                .findFirst().orElseThrow();
    }

    public String view() { return view; }
    public int status() { return status; }
    public boolean adminArea() { return adminArea; }
    public String tab() { return tab; }
    public String title() { return title; }
    public String help() { return help; }

    /** What the note of an IP block made from a row of the list says. */
    public String blockReason() {
        return title + "(" + status + ") 반복";
    }
}
