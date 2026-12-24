package com.javaboard.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;

/**
 * A sign-in form sent once more after it signed its browser in: the button pressed twice, or the page left open in
 * another tab. Signing in changed the form token, so the form fails the CSRF check; the browser goes on, signed in, instead
 * of to an error page (403): an administrator to the dashboard, a member back to the sign-in page's address, which passes
 * them on to the page they came from. Only for the account the form names: a form filled in for another account is refused
 * by {@code delegate} as before, so nobody goes on as someone else without noticing. Nobody is signed in here.
 */
public final class SignedInAlreadyHandler implements AccessDeniedHandler {

    private final AccountKind kind;
    private final RequestMatcher signInForm;
    private final AccessDeniedHandler delegate;

    public SignedInAlreadyHandler(AccountKind kind, AccessDeniedHandler delegate) {
        this.kind = kind;
        this.signInForm = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, kind.loginPage());
        this.delegate = delegate;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException, ServletException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (exception instanceof CsrfException && signInForm.matches(request) && names(request, authentication)
                && !response.isCommitted()) {
            response.sendRedirect(request.getContextPath() + onwards(request, authentication));
            return;
        }
        delegate.handle(request, response, exception);
    }

    private String onwards(HttpServletRequest request, Authentication authentication) {
        var home = LandingPageSuccessHandler.homeOf(authentication);
        return kind != AccountKind.MEMBER ? home
                : PageBefore.of(request).filter(page -> page.startsWith(kind.loginPage() + "?")).orElse(home);
    }

    /** Whether the form was filled in for the account that is signed in, on this kind's side of the site. */
    private boolean names(HttpServletRequest request, Authentication authentication) {
        var username = request.getParameter(UsernamePasswordAuthenticationFilter.SPRING_SECURITY_FORM_USERNAME_KEY);
        return username != null && authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal
                && kind.matches(authentication) && username.strip().equals(authentication.getName());
    }
}
