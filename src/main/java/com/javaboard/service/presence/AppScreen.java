package com.javaboard.service.presence;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The member app's screens, each told by the mapping pattern of the request that fills it, in the same words as
 * {@link SiteScreens}. Only requests made by opening a screen are listed; the rest say nothing about where someone is.
 * The names are stored with the app's statistics ({@code app_daily_screens}), so a name in use stays.
 */
public enum AppScreen {
    HOME("첫 화면", "/api/v1/home"),
    BOARD("게시판 목록", "/api/v1/boards/{code}/articles"),
    ARTICLE("게시글 보기", "/api/v1/boards/{code}/articles/{id}"),
    REGISTER("회원가입", "/api/v1/auth/register"),
    MESSAGES("쪽지함", "/api/v1/messages", "/api/v1/messages/{id}", "/api/v1/messages/compose"),
    MY_PAGE("마이페이지", "/api/v1/me/articles", "/api/v1/me/comments", "/api/v1/me/scraps", "/api/v1/me/points",
            "/api/v1/me/profile", "/api/v1/me/reports", "/api/v1/me/sign-ins"),
    NOTIFICATIONS("알림", "/api/v1/notifications"),
    SEARCH("검색", "/api/v1/search"),
    ATTENDANCE("출석체크", "/api/v1/attendance"),
    RANKINGS("회원순위", "/api/v1/rankings"),
    GAMES("미니 게임", "/api/v1/games", "/api/v1/games/snail", "/api/v1/games/vote");

    private static final Map<String, AppScreen> BY_PATTERN = Arrays.stream(values())
            .flatMap(screen -> screen.patterns.stream().map(pattern -> Map.entry(pattern, screen)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    private static final Map<String, AppScreen> BY_NAME = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(AppScreen::name, Function.identity()));

    private final String label;
    private final List<String> patterns;

    AppScreen(String label, String... patterns) {
        this.label = label;
        this.patterns = List.of(patterns);
    }

    /** The screen this request opens; {@code null} when it opens none (a count, an image, sending something). */
    public static AppScreen opened(HttpServletRequest request) {
        return "GET".equals(request.getMethod())
                ? BY_PATTERN.get(String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE))) : null;
    }

    /**
     * The screen this request shows anew, for counting views; {@code null} for the next pages of a list, which the app
     * adds below while the reader scrolls. A board's list always says its page: without one it is the first screen
     * filling itself with the member's favourite boards.
     */
    public static AppScreen viewed(HttpServletRequest request) {
        var screen = opened(request);
        var page = request.getParameter("page");
        return "1".equals(page) || page == null && screen != BOARD ? screen : null;
    }

    /** As administrators read a stored name; the name itself for a screen that is no more. */
    public static String label(String name) {
        var screen = BY_NAME.get(name);
        return screen == null ? name : screen.label;
    }

    public String label() {
        return label;
    }
}
