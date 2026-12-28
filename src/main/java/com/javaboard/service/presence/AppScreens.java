package com.javaboard.service.presence;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;

/**
 * The name of the member app's screen by the mapping pattern of the request that fills it, in the same words as
 * {@link SiteScreens}. Only requests made by opening a screen are listed; the rest say nothing about where someone is.
 */
public final class AppScreens {

    private static final Map<String, String> SCREENS = Map.ofEntries(
            Map.entry("/api/v1/home", "첫 화면"),
            Map.entry("/api/v1/boards/{code}/articles", "게시판 목록"),
            Map.entry("/api/v1/boards/{code}/articles/{id}", "게시글 보기"),
            Map.entry("/api/v1/auth/register", "회원가입"),
            Map.entry("/api/v1/messages", "쪽지함"),
            Map.entry("/api/v1/messages/{id}", "쪽지함"),
            Map.entry("/api/v1/messages/compose", "쪽지함"),
            Map.entry("/api/v1/me/articles", "마이페이지"),
            Map.entry("/api/v1/me/comments", "마이페이지"),
            Map.entry("/api/v1/me/scraps", "마이페이지"),
            Map.entry("/api/v1/me/points", "마이페이지"),
            Map.entry("/api/v1/me/profile", "마이페이지"),
            Map.entry("/api/v1/me/reports", "마이페이지"),
            Map.entry("/api/v1/me/sign-ins", "마이페이지"),
            Map.entry("/api/v1/notifications", "알림"),
            Map.entry("/api/v1/search", "검색"),
            Map.entry("/api/v1/attendance", "출석체크"),
            Map.entry("/api/v1/rankings", "회원순위"),
            Map.entry("/api/v1/games", "미니 게임"),
            Map.entry("/api/v1/games/snail", "미니 게임"));

    private AppScreens() {
    }

    /** The screen this request opens; {@code null} when it opens none (a count, an image, sending something). */
    public static String opened(HttpServletRequest request) {
        return "GET".equals(request.getMethod())
                ? SCREENS.get(String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE))) : null;
    }
}
