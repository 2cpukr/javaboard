package com.javaboard.security.app;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.CheckedAccount;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SecurityProblemWriter;
import com.javaboard.service.app.AppSessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Signs in each member app request that carries {@code Authorization: Bearer <access token>} ({@code /api/v1/**}). A
 * token that is unknown, ran out, or whose account changed (blocked, withdrawn, new password) gets 401 with
 * {@code WWW-Authenticate: Bearer error="invalid_token"}, so the app refreshes or signs in again. Requests without a
 * token go on as visitors. The app is for members: an administrator account is refused like an invalid token.
 * Nothing is kept in a session: every request carries its token.
 */
@Component
public class AppTokenAuthentication {

    private static final String BEARER = "Bearer ";
    /** Request attribute: the id of the app sign-in behind this request. */
    private static final String SESSION_ATTRIBUTE = AppTokenAuthentication.class.getName() + ".SESSION";
    static final String INVALID_TOKEN = "로그인이 만료되었습니다. 다시 로그인해 주세요.";

    private final AppSessionService sessions;
    private final SecurityProblemWriter problems;

    public AppTokenAuthentication(AppSessionService sessions, SecurityProblemWriter problems) {
        this.sessions = sessions;
        this.problems = problems;
    }

    /** The id of the app sign-in that made this request, if it carried a valid token. */
    public static Optional<Long> sessionId(HttpServletRequest request) {
        return request.getAttribute(SESSION_ATTRIBUTE) instanceof Long id ? Optional.of(id) : Optional.empty();
    }

    /** The id of the app sign-in that made this request; 401 when there is none. */
    public static Long requireSessionId(HttpServletRequest request) {
        return sessionId(request).orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."));
    }

    public OncePerRequestFilter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                var header = request.getHeader(HttpHeaders.AUTHORIZATION);
                if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
                    chain.doFilter(request, response);
                    return;
                }
                var signedIn = sessions.find(header.substring(BEARER.length()).strip())
                        .filter(found -> found.account().activeAdminUserId() == null)
                        .map(found -> {
                            request.setAttribute(SESSION_ATTRIBUTE, found.sessionId());
                            // The account as the token check read it: no second read of the user for the principal,
                            // the page header or the permission check.
                            CheckedAccount.remember(request, found.userId(), found.account());
                            return DatabaseUserPrincipal.activeMember(found.userId(), found.account());
                        });
                if (signedIn.isEmpty()) {
                    invalidToken(request, response);
                    return;
                }
                var principal = signedIn.get();
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null,
                        principal.getAuthorities()));
                SecurityContextHolder.setContext(context);
                chain.doFilter(request, response);
            }
        };
    }

    /** For requests that need a signed-in member and carry no token: 401 asking for a Bearer token. */
    public AuthenticationEntryPoint entryPoint() {
        return (request, response, exception) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            problems.write(request, response, HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        };
    }

    private void invalidToken(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
        problems.write(request, response, HttpStatus.UNAUTHORIZED, INVALID_TOKEN);
    }
}
