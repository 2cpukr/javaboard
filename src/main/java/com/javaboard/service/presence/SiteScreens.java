package com.javaboard.service.presence;

import java.util.List;
import java.util.Map;

/**
 * The name of a site page by its mapping pattern, for telling administrators where a visitor is without the address.
 * A page not listed (a site's own, or a new one) is {@value #OTHER}, so nothing private shows by being forgotten here.
 */
final class SiteScreens {

    static final String OTHER = "그 밖의 화면";

    private record Screen(String start, String name) {
    }

    private static final Map<String, String> PAGES = Map.of("/", "첫 화면", "/boards/{code}", "게시판 목록",
            "/boards/{code}/{id}", "게시글 보기", "/boards/{code}/write", "글쓰기", "/boards/{code}/{id}/reply", "글쓰기",
            "/boards/{code}/{id}/edit", "글쓰기", "/boards/{code}/{id}/relist", "글쓰기");

    /** By how the pattern starts; the first match wins. */
    private static final List<Screen> SCREENS = List.of(
            new Screen("/login", "로그인"), new Screen("/register", "회원가입"), new Screen("/messages", "쪽지함"),
            new Screen("/members/{publicId}/message", "쪽지함"), new Screen("/my", "마이페이지"),
            new Screen("/notifications", "알림"), new Screen("/recent", "최근 게시글"), new Screen("/popular", "인기글"), new Screen("/links", "오늘의 링크"), new Screen("/write", "글쓰기"), new Screen("/search", "검색"),
            new Screen("/attendance", "출석체크"), new Screen("/rankings", "회원순위"), new Screen("/games", "미니 게임"), new Screen("/legal/", "약관·방침"));

    private SiteScreens() {
    }

    static String name(String pattern) {
        var exact = PAGES.get(pattern);
        return exact != null ? exact : SCREENS.stream().filter(screen -> pattern.startsWith(screen.start())).map(Screen::name).findFirst()
                .orElse(OTHER);
    }
}
