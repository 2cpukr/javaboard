package com.javaboard.security.turnstile;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Where administrators may ask for the Cloudflare Turnstile check (site setting {@value TurnstileSettings#PLACES_KEY}).
 * {@link #SITE} is every site page ({@code @SitePage} controllers, GET) on the first visit of who is not
 * signed in; the others are their form pages and submissions. A visitor without a valid pass ({@link TurnstilePass}) is sent to the check first.
 */
public enum TurnstilePlace {

    REGISTER("회원가입", any("/register", "/register/social")),
    LOGIN("회원 로그인", any("/login")),
    FIND_ACCOUNT("아이디·비밀번호 찾기", any("/find-id", "/find-password")),
    ADMIN_LOGIN("관리자 로그인", any("/admin/login")),
    WRITE("글·댓글·쪽지·덕담 쓰기", new OrRequestMatcher(
            path(HttpMethod.GET, "/boards/*/write"), path(HttpMethod.POST, "/boards/*/write"),
            path(HttpMethod.GET, "/boards/*/*/reply"), path(HttpMethod.POST, "/boards/*/*/reply"),
            path(HttpMethod.GET, "/boards/*/*/relist"), path(HttpMethod.POST, "/boards/*/*/relist"),
            path(HttpMethod.POST, "/boards/*/*/comments"), path(HttpMethod.POST, "/boards/*/lines"),
            signedIn(true, any("/boards/*/contact")),
            path(HttpMethod.GET, "/messages/write"), path(HttpMethod.POST, "/messages/write"),
            path(HttpMethod.POST, "/attendance"))),
    /** The 상담 문의 form of who is not signed in; a signed-in member's is {@link #WRITE}. */
    GUEST_INQUIRY("비회원 상담 문의", signedIn(false, any("/boards/*/contact"))),
    SITE("사이트 첫 방문", null),
    /** {@link #SITE} for signed-in members too; while Cloudflare cannot answer it follows {@link #SITE}. */
    SITE_ALL("사이트 첫 방문 (비회원+회원)", null);

    private final String label;
    private final RequestMatcher matcher;

    TurnstilePlace(String label, RequestMatcher matcher) {
        this.label = label;
        this.matcher = matcher;
    }

    public String label() {
        return label;
    }

    /** Whether the request is one of this place's pages or submissions; never for {@link #SITE} and {@link #SITE_ALL}. */
    public boolean matches(HttpServletRequest request) {
        return matcher != null && matcher.matches(request);
    }

    private static RequestMatcher signedIn(boolean expected, RequestMatcher pages) {
        return request -> pages.matches(request) && (request.getUserPrincipal() != null) == expected;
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
