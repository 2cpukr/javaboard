package com.javaboard.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;
import java.util.Map;

/**
 * An admin screen saving after its sign-in ran out is refused with nobody signed in: by the sign-in check
 * ({@link #entryPoint}) as a rule, as the browser keeps the CSRF cookie longer than the server keeps the session, and by the
 * CSRF check when that cookie is gone too. When the browser still sends the session cookie of that ended session, the answer
 * is 401 with {@code signedOut: true}, and the screen (admin/common-ui/api.js) offers to sign in again in a new tab and save
 * once more. A browser where a member signed in meanwhile gets the same offer with its 403. No address is sent: the screen links to its own sign-in page. Any other refused request (no session cookie, an administrator without the right, not the
 * admin API) is handled by {@code delegate} as before, so the answer tells a stranger nothing new.
 */
public final class ExpiredAdminSessionHandler implements AccessDeniedHandler {

    public static final String DETAIL = "로그인이 끊겨 저장하지 못했습니다.";

    private static final AuthenticationTrustResolver TRUST = new AuthenticationTrustResolverImpl();

    private final RequestMatcher adminApi;
    private final SecurityProblemWriter writer;
    private final AccessDeniedHandler delegate;

    public ExpiredAdminSessionHandler(RequestMatcher adminApi, SecurityProblemWriter writer, AccessDeniedHandler delegate) {
        this.adminApi = adminApi;
        this.writer = writer;
        this.delegate = delegate;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException, ServletException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (exception instanceof CsrfException && (authentication == null || TRUST.isAnonymous(authentication))
                && sessionEnded(request) && !response.isCommitted()) {
            writer.write(request, response, HttpStatus.UNAUTHORIZED, DETAIL, Map.of("signedOut", true));
            return;
        }
        // A member signed in on the same browser and took the administrator's place in its session.
        if (authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal
                && AccountKind.MEMBER.matches(authentication) && !HttpMethod.GET.matches(request.getMethod())
                && adminApi.matches(request) && !response.isCommitted()) {
            writer.write(request, response, HttpStatus.FORBIDDEN, DETAIL, Map.of("signedOut", true));
            return;
        }
        delegate.handle(request, response, exception);
    }

    /**
     * The same offer where nobody is signed in and the CSRF token was still good. Reading keeps its own words, as
     * nothing may have been saved then, but makes the offer too: some dialogs read once more before they save
     * (adminDialogs.loaded).
     */
    public AuthenticationEntryPoint entryPoint(AuthenticationEntryPoint signedOut) {
        return (request, response, exception) -> {
            if (!sessionEnded(request) || response.isCommitted()) {
                signedOut.commence(request, response, exception);
                return;
            }
            writer.write(request, response, HttpStatus.UNAUTHORIZED, HttpMethod.GET.matches(request.getMethod())
                    ? ProblemAuthenticationEntryPoint.DETAIL : DETAIL, Map.of("signedOut", true));
        };
    }

    /** An admin API request with the cookie of a session the server no longer has. */
    private boolean sessionEnded(HttpServletRequest request) {
        return request.getRequestedSessionId() != null && !request.isRequestedSessionIdValid() && adminApi.matches(request);
    }
}
