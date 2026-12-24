package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

/**
 * Where signing out on the site leads: home, as much of what a member sees is not for visitors. On a page everyone sees
 * ({@link PagesForEveryone}: a post or a list of an open board) the member stays, now as a visitor, so a post being read is
 * not lost. That is asked before the browser is sent on, so nobody who signs out is told they may not see a page, or
 * asked to sign in.
 */
@Component
class MemberSignOut implements LogoutSuccessHandler {

    private final List<PagesForEveryone> pages;
    private final RedirectStrategy redirects = new DefaultRedirectStrategy();

    MemberSignOut(List<PagesForEveryone> pages) {
        this.pages = pages;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        redirects.sendRedirect(request, response,
                PageBefore.of(request).filter(this::forEveryone).orElse(LandingPageSuccessHandler.MEMBER_HOME));
    }

    private boolean forEveryone(String page) {
        int query = page.indexOf('?');
        var path = query < 0 ? page : page.substring(0, query);
        return pages.stream().anyMatch(known -> known.shows(path));
    }
}
