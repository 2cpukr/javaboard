package com.javaboard.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.access.AuthorizationManagerWebInvocationPrivilegeEvaluator.HttpServletRequestTransformer;
import org.springframework.security.web.access.PathPatternRequestTransformer;
import org.springframework.security.web.access.WebInvocationPrivilegeEvaluator;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Where signing out on the site leads: the member stays on the page they were on, now as a visitor, so a post being read is
 * not lost to a press on 로그아웃. A page visitors may not open (마이페이지, messages, a form being written), another site or
 * an unknown page leads to the home page. Which pages visitors may open is asked of the security rules themselves.
 */
@Component
class MemberSignOut implements LogoutSuccessHandler {

    private static final Authentication VISITOR = new AnonymousAuthenticationToken("visitor", "visitor",
            AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));

    /** Looked up when used: the rules are part of the security chains, which are built with this. */
    private final ObjectProvider<WebInvocationPrivilegeEvaluator> rules;
    private final RedirectStrategy redirects = new DefaultRedirectStrategy();

    MemberSignOut(ObjectProvider<WebInvocationPrivilegeEvaluator> rules) {
        this.rules = rules;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        redirects.sendRedirect(request, response, PageBefore.of(request).filter(page -> openToVisitors(request, page))
                .orElse(LandingPageSuccessHandler.MEMBER_HOME));
    }

    private boolean openToVisitors(HttpServletRequest request, String page) {
        int query = page.indexOf('?');
        return rules.getObject().isAllowed(request.getContextPath(), query < 0 ? page : page.substring(0, query),
                HttpMethod.GET.name(), VISITOR);
    }

    /**
     * The rules are asked about a page nobody has requested. Spring makes up a request for that, which cannot say what
     * kind of request it is, but the first rule of the site looks at that (error pages): an ordinary one.
     */
    @Component
    static class OrdinaryRequest implements HttpServletRequestTransformer {

        private final HttpServletRequestTransformer paths = new PathPatternRequestTransformer();

        @Override
        public HttpServletRequest transform(HttpServletRequest request) {
            return new HttpServletRequestWrapper(paths.transform(request)) {
                @Override
                public DispatcherType getDispatcherType() {
                    return DispatcherType.REQUEST;
                }
            };
        }
    }
}
