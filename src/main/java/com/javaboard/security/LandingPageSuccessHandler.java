package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;

/**
 * Sends a signed-in user to their home page: administrators to the admin dashboard, members to the site home page (with their profile card).
 * Members never land in the admin area.
 */
public class LandingPageSuccessHandler implements AuthenticationSuccessHandler {

    public static final String ADMIN_HOME = "/admin/dashboard";
    public static final String MEMBER_HOME = "/";
    /** Request attribute: a page of this site to land on instead (e.g. the new OTP recovery codes). */
    public static final String NEXT_ATTRIBUTE = "javaboard.login.NEXT";
    /** Session attribute: the page a member was on when they had to sign in (an AI app asking to connect). */
    static final String RETURN_ATTRIBUTE = "javaboard.login.RETURN";

    private final RedirectStrategy redirects = new DefaultRedirectStrategy();

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        var home = homeOf(authentication);
        redirects.sendRedirect(request, response,
                request.getAttribute(NEXT_ATTRIBUTE) instanceof String next && sitePath(next) ? next
                        : MEMBER_HOME.equals(home) ? takeReturn(request).orElse(home) : home);
    }

    /** Pages not worth coming back to after signing in (the sign-in and account pages themselves). */
    private static final java.util.List<String> NOT_RETURNED = java.util.List.of("/login", "/logout", "/register",
            "/find-id", "/find-password", "/admin");

    /**
     * Brings the member back to {@code path} (a page of this site, not a sign-in or account page) once they signed in,
     * by form or SNS.
     */
    public static void returnAfterSignIn(HttpServletRequest request, String path) {
        if (sitePath(path) && NOT_RETURNED.stream().noneMatch(page -> path.equals(page) || path.startsWith(page + "/")
                || path.startsWith(page + "?"))) {
            request.getSession().setAttribute(RETURN_ATTRIBUTE, path);
        }
    }

    /** The page to come back to after signing in, once. */
    public static java.util.Optional<String> takeReturn(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute(RETURN_ATTRIBUTE) instanceof String path)) {
            return java.util.Optional.empty();
        }
        session.removeAttribute(RETURN_ATTRIBUTE);
        return sitePath(path) ? java.util.Optional.of(path) : java.util.Optional.empty();
    }

    private static boolean sitePath(String path) {
        return path != null && path.startsWith("/") && !path.startsWith("//") && !path.contains("\\")
                && path.chars().noneMatch(Character::isISOControl);
    }

    public static String homeOf(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() != null ? ADMIN_HOME : MEMBER_HOME;
    }
}
