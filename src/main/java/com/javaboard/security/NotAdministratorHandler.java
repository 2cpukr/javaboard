package com.javaboard.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;

/**
 * An admin page asked for by a browser that is not signed in as an administrator: the administrator's sign-in ran out,
 * or a member signed in on the same browser and took the session's place. It goes to the admin sign-in page, as a
 * browser without any sign-in does ({@code signIn}), instead of to a bare 403. Nothing opens: signing in there takes an
 * administrator's password and second step as always. An administrator without the right to the page, a sign-in form
 * with a wrong token and requests that are not pages are refused by {@code delegate} as before.
 */
public final class NotAdministratorHandler implements AccessDeniedHandler {

    private final RequestMatcher pageRequests;
    private final AuthenticationEntryPoint signIn;
    private final AccessDeniedHandler delegate;
    private final RequestMatcher signInForm = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, AccountKind.ADMINISTRATOR.loginPage());

    public NotAdministratorHandler(RequestMatcher pageRequests, AuthenticationEntryPoint signIn, AccessDeniedHandler delegate) {
        this.pageRequests = pageRequests;
        this.signIn = signIn;
        this.delegate = delegate;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException, ServletException {
        if (!AccountKind.ADMINISTRATOR.matches(SecurityContextHolder.getContext().getAuthentication())
                && pageRequests.matches(request) && !signInForm.matches(request) && !response.isCommitted()) {
            signIn.commence(request, response, new InsufficientAuthenticationException("Not an administrator", exception));
            return;
        }
        delegate.handle(request, response, exception);
    }
}
