package com.javaboard.security.turnstile;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Where administrators may ask for the Cloudflare Turnstile check (site setting {@value TurnstileSettings#PLACES_KEY}).
 * {@link #SITE} is every site page ({@code @SitePage} controllers, GET) on a visitor's first visit; the others are
 * their form pages and submissions. A visitor without a valid pass ({@link TurnstilePass}) is sent to the check first.
 */
public enum TurnstilePlace {

    SITE("사이트 첫 방문", null),
    REGISTER("회원가입", any("/register", "/register/social")),
    LOGIN("회원 로그인", any("/login")),
    FIND_ACCOUNT("아이디·비밀번호 찾기", any("/find-id", "/find-password")),
    ADMIN_LOGIN("관리자 로그인", any("/admin/login")),
    WRITE("글·댓글·쪽지·덕담 쓰기", new OrRequestMatcher(
            path(HttpMethod.GET, "/boards/*/write"), path(HttpMethod.POST, "/boards/*/write"),
            path(HttpMethod.GET, "/boards/*/*/reply"), path(HttpMethod.POST, "/boards/*/*/reply"),
            path(HttpMethod.GET, "/boards/*/*/relist"), path(HttpMethod.POST, "/boards/*/*/relist"),
            path(HttpMethod.POST, "/boards/*/*/comments"), path(HttpMethod.POST, "/boards/*/lines"),
            path(HttpMethod.GET, "/boards/*/contact"), path(HttpMethod.POST, "/boards/*/contact"),
            path(HttpMethod.GET, "/messages/write"), path(HttpMethod.POST, "/messages/write"),
            path(HttpMethod.POST, "/attendance")));

    private final String label;
    private final RequestMatcher matcher;

    TurnstilePlace(String label, RequestMatcher matcher) {
        this.label = label;
        this.matcher = matcher;
    }

    public String label() {
        return label;
    }

    /** Whether the request is one of this place's pages or submissions; never for {@link #SITE}. */
    public boolean matches(HttpServletRequest request) {
        return matcher != null && matcher.matches(request);
    }

    private static RequestMatcher any(String... paths) {
        var matchers = new java.util.ArrayList<RequestMatcher>();
        for (var path : paths) {
            matchers.add(path(HttpMethod.GET, path));
            matchers.add(path(HttpMethod.POST, path));
        }
        return new OrRequestMatcher(matchers);
    }

    private static RequestMatcher path(HttpMethod method, String pattern) {
        return PathPatternRequestMatcher.withDefaults().matcher(method, pattern);
    }
}
