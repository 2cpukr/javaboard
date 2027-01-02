package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;

/**
 * Sends a signed-in user back to the page they were on when they had to sign in, or to their home page: administrators to the admin dashboard, members to the site home page (with their profile card).
 * Members never land in the admin area.
 */
public class LandingPageSuccessHandler implements AuthenticationSuccessHandler {

    public static final String ADMIN_HOME = "/admin/dashboard";
    public static final String MEMBER_HOME = "/";
    /** Request attribute: a page of this site to land on instead (e.g. the new OTP recovery codes). */
    public static final String NEXT_ATTRIBUTE = "javaboard.login.NEXT";
    /** Session attribute: the page a member was on when they had to sign in (an AI app asking to connect). */
    static final String RETURN_ATTRIBUTE = "javaboard.login.RETURN";
    /** Session attribute: the admin page an administrator was on when their sign-in ran out. Never used for a member. */
    static final String ADMIN_RETURN_ATTRIBUTE = "javaboard.login.ADMIN_RETURN";

    private final RedirectStrategy redirects = new DefaultRedirectStrategy();

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        var home = homeOf(authentication);
        redirects.sendRedirect(request, response,
                request.getAttribute(NEXT_ATTRIBUTE) instanceof String next && sitePath(next) ? next
                        : takeReturn(request, MEMBER_HOME.equals(home) ? RETURN_ATTRIBUTE : ADMIN_RETURN_ATTRIBUTE).orElse(home));
    }

    /** Pages not worth coming back to after signing in (the sign-in and account pages themselves). */
    private static final java.util.List<String> NOT_RETURNED = java.util.List.of("/login", "/logout", "/register",
            "/find-id", "/find-password", "/connect-sns", "/admin");
    private static final java.util.List<String> ADMIN_NOT_RETURNED = java.util.List.of(ADMIN_HOME, "/admin/login", "/admin/logout");

    /**
     * Brings the member back to {@code path} (a page of this site, not a sign-in or account page) once they signed in,
     * by form or SNS.
     */
    public static void returnAfterSignIn(HttpServletRequest request, String path) {
        if (worthReturning(path)) {
            request.getSession().setAttribute(RETURN_ATTRIBUTE, path);
        }
    }

    /** Brings the administrator back to {@code path} (an admin page) once they signed in, second step included. */
    public static void returnAfterAdminSignIn(HttpServletRequest request, String path) {
        if (worthReturningAdmin(path)) {
            request.getSession().setAttribute(ADMIN_RETURN_ATTRIBUTE, path);
        }
    }

    /** Whether {@code path} is an admin page other than the dashboard, where they land anyway, and the sign-in pages. */
    static boolean worthReturningAdmin(String path) {
        return sitePath(path) && path.startsWith("/admin/") && path.length() > "/admin/".length()
                && !path.contains("..") && ADMIN_NOT_RETURNED.stream().noneMatch(page -> isOrIsUnder(path, page));
    }

    /** Where a member who opens the sign-in page while signed in goes on to: {@code path}, or the home page. */
    public static String goOnTo(String path) {
        return worthReturning(path) ? path : MEMBER_HOME;
    }

    private static boolean worthReturning(String path) {
        return sitePath(path) && NOT_RETURNED.stream().noneMatch(page -> isOrIsUnder(path, page));
    }

    private static boolean isOrIsUnder(String path, String page) {
        return path.equals(page) || path.startsWith(page + "/") || path.startsWith(page + "?");
    }

    /** The page to come back to after signing in, once. */
    public static java.util.Optional<String> takeReturn(HttpServletRequest request) {
        return takeReturn(request, RETURN_ATTRIBUTE);
    }

    private static java.util.Optional<String> takeReturn(HttpServletRequest request, String attribute) {
        var page = pendingReturn(request, attribute);
        var session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(attribute);
        }
        return page;
    }

    /** The page to come back to, left for the sign-in still to come. */
    static java.util.Optional<String> pendingReturn(HttpServletRequest request) {
        return pendingReturn(request, RETURN_ATTRIBUTE);
    }

    private static java.util.Optional<String> pendingReturn(HttpServletRequest request, String attribute) {
        var session = request.getSession(false);
        return session != null && session.getAttribute(attribute) instanceof String path && sitePath(path)
                ? java.util.Optional.of(path) : java.util.Optional.empty();
    }

    /** Whether {@code path} is a page of this site, never an address that leads to another one. */
    static boolean sitePath(String path) {
        return path != null && path.startsWith("/") && !path.startsWith("//") && !path.contains("\\")
                && path.chars().noneMatch(Character::isISOControl);
    }

    public static String homeOf(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() != null ? ADMIN_HOME : MEMBER_HOME;
    }
}
