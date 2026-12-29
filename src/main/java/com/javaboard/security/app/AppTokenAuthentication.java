package com.javaboard.security.app;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.exception.BusinessException;
import com.javaboard.exception.ProblemCode;
import com.javaboard.security.AdminArea;
import com.javaboard.security.CheckedAccount;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.SecurityProblemWriter;
import com.javaboard.service.app.AppSessionService;
import com.javaboard.service.restriction.SiteRestrictions;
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
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Signs in each member app request that carries {@code Authorization: Bearer <access token>} ({@code /api/v1/**}). A
 * token that is unknown, ran out, or whose account changed (blocked, withdrawn, new password) gets 401 with
 * {@code WWW-Authenticate: Bearer error="invalid_token"}, so the app refreshes or signs in again. Requests without a
 * token go on as visitors. The app is for members: an administrator account is refused like an invalid token.
 * Nothing is kept in a session: every request carries its token. An AI app's sign-in (MCP connector) is refused here;
 * {@link #mcpFilter} takes only those. While members may not sign in ({@link SiteRestrictions#memberSignInClosed}) a token is
 * not looked at: the request goes on as a visitor's, and the app keeps its tokens for afterwards.
 */
@Component
public class AppTokenAuthentication {

    private static final String BEARER = "Bearer ";
    /** Request attribute: the id of the app sign-in behind this request. */
    private static final String SESSION_ATTRIBUTE = AppTokenAuthentication.class.getName() + ".SESSION";
    /** Request attribute: the AI app (MCP client row id) an AI app's sign-in is for. */
    private static final String MCP_CLIENT_ATTRIBUTE = AppTokenAuthentication.class.getName() + ".MCP_CLIENT";
    /** Request attribute: the member lets that AI app write too. */
    private static final String MCP_WRITE_ATTRIBUTE = AppTokenAuthentication.class.getName() + ".MCP_WRITE";
    /** Signing out of the app, which works while members may not sign in. */
    private static final String SIGN_OUT = "/api/v1/auth/logout";
    static final String INVALID_TOKEN = "로그인이 만료되었습니다. 다시 로그인해 주세요.";

    /** The fixed path recorded for a refused AI app token (never the raw request, which carries the token). */
    private static final String MCP_MEMBER_PATH = "/mcp/member";

    private final AppSessionService sessions;
    private final SecurityProblemWriter problems;
    private final SecurityFailureAuditor auditor;
    private final SiteRestrictions restrictions;

    public AppTokenAuthentication(AppSessionService sessions, SecurityProblemWriter problems,
                                  SecurityFailureAuditor auditor, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.sessions = sessions;
        this.problems = problems;
        this.auditor = auditor;
    }

    /** The id of the app sign-in that made this request, if it carried a valid token. */
    public static Optional<Long> sessionId(HttpServletRequest request) {
        return request.getAttribute(SESSION_ATTRIBUTE) instanceof Long id ? Optional.of(id) : Optional.empty();
    }

    /** The AI app (MCP client row id) whose token made this request, if it carried one. */
    public static Optional<Long> mcpClientId(HttpServletRequest request) {
        return request.getAttribute(MCP_CLIENT_ATTRIBUTE) instanceof Long id ? Optional.of(id) : Optional.empty();
    }

    /** Whether the member lets the AI app whose token made this request write posts and comments. */
    public static boolean mcpWrite(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(MCP_WRITE_ATTRIBUTE));
    }

    /** {@link #mcpClientId(HttpServletRequest)} of the request this thread serves; {@code null} for none or outside one. */
    public static Long currentMcpClientId() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? mcpClientId(attributes.getRequest()).orElse(null) : null;
    }

    /** The id of the app sign-in that made this request; 401 when there is none. */
    public static Long requireSessionId(HttpServletRequest request) {
        return sessionId(request).orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."));
    }

    public OncePerRequestFilter filter() {
        return filter(false, request -> "Bearer error=\"invalid_token\"", request -> false);
    }

    /**
     * The same for an AI app's sign-in (MCP connector) on the requests {@code skip} does not leave out: only AI app
     * tokens pass, and a bad one is answered with {@code challenge} (which tells the AI app where to sign in again).
     */
    public OncePerRequestFilter mcpFilter(Function<HttpServletRequest, String> challenge,
                                          Predicate<HttpServletRequest> skip) {
        return filter(true, challenge, skip);
    }

    private OncePerRequestFilter filter(boolean mcp, Function<HttpServletRequest, String> challenge,
                                        Predicate<HttpServletRequest> skip) {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return skip.test(request);
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                var header = request.getHeader(HttpHeaders.AUTHORIZATION);
                if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
                    chain.doFilter(request, response);
                    return;
                }
                if (restrictions.memberSignInClosed() && !SIGN_OUT.equals(AdminArea.path(request))) {
                    if (mcp) {
                        refuseClosed(request, response);
                    } else {
                        chain.doFilter(request, response);
                    }
                    return;
                }
                var signedIn = sessions.find(header.substring(BEARER.length()).strip())
                        .filter(found -> found.account().activeAdminUserId() == null && found.mcp() == mcp)
                        .map(found -> {
                            request.setAttribute(SESSION_ATTRIBUTE, found.sessionId());
                            if (found.mcpClientId() != null) {
                                request.setAttribute(MCP_CLIENT_ATTRIBUTE, found.mcpClientId());
                                request.setAttribute(MCP_WRITE_ATTRIBUTE, found.mcpWrite());
                            }
                            // The account as the token check read it: no second read of the user for the principal,
                            // the page header or the permission check.
                            CheckedAccount.remember(request, found.userId(), found.account());
                            return DatabaseUserPrincipal.activeMember(found.userId(), found.account());
                        });
                if (signedIn.isEmpty()) {
                    if (mcp) {
                        // A Bearer token was presented on member MCP but refused (unknown, expired, an administrator's,
                        // or not an AI app token). Record it in the common security log under the per-address cap, so a
                        // flood of probes cannot fill the log and the token value is never stored.
                        auditor.recordFailure(AuditAction.ACCESS_DENIED, MCP_MEMBER_PATH, "MCP_INVALID_TOKEN",
                                request.getRemoteAddr(), SecurityFailureAuditor.userAgent(request));
                    }
                    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, challenge.apply(request));
                    problems.write(request, response, HttpStatus.UNAUTHORIZED, INVALID_TOKEN);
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

    /**
     * {@code signInFirst}, but while members may not sign in ({@link SiteRestrictions#memberSignInClosed}) 403 with the
     * notice: a 401 would have the app refresh its tokens for nothing.
     */
    public AuthenticationEntryPoint unlessClosed(AuthenticationEntryPoint signInFirst) {
        return (request, response, exception) -> {
            if (restrictions.memberSignInClosed()) {
                refuseClosed(request, response);
            } else {
                signInFirst.commence(request, response, exception);
            }
        };
    }

    private void refuseClosed(HttpServletRequest request, HttpServletResponse response) throws IOException {
        problems.write(request, response, HttpStatus.FORBIDDEN, restrictions.said(SiteRestrictions.SIGN_IN_CLOSED),
                Map.of(ProblemCode.NAME, ProblemCode.SIGN_IN_CLOSED));
    }
}
