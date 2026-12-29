package com.javaboard.security.restriction;

import com.javaboard.exception.PageErrors;
import com.javaboard.exception.ProblemCode;
import com.javaboard.security.AccountKind;
import com.javaboard.security.AdminArea;
import com.javaboard.security.SecurityProblemWriter;
import com.javaboard.security.app.AppHandoff;
import com.javaboard.service.restriction.SiteRestrictions;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Refuses what administrators closed for now ({@link SiteRestrictions}) in one place for the site and the member app:
 * <ul>
 *   <li>while members may not sign in: every way to sign in. A page goes to the login page, which tells why;</li>
 *   <li>while the site is read-only: every request that sends something (not GET) and the forms to write in, so nobody
 *   writes a long post for nothing, except {@link OpenWhileReadOnly}.</li>
 * </ul>
 * An administrator signed in as one ({@link AccountKind#ADMINISTRATOR}) writes as always, and the admin area with its
 * sign-in is never asked about. An AI app's writing is closed by {@code McpController}, whose reading is a POST too.
 */
@Component
public class SiteRestrictionFilter {

    private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();

    private final SiteRestrictions restrictions;
    private final SecurityProblemWriter problems;
    /** The ways to sign in as a member; the login page itself is only read. */
    private final RequestMatcher signingIn = matcher(Stream.of("/login/**", "/oauth2/authorization/**", AppHandoff.START + "**",
            "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/social/**"), null);
    private final RequestMatcher loginPage = PATHS.matcher(HttpMethod.GET, "/login");
    private final RequestMatcher writingForms = matcher(Stream.of("/write", "/boards/*/write/**", "/boards/*/*/edit", "/boards/*/*/reply",
            "/boards/*/*/relist", "/boards/*/*/report", "/boards/*/*/comments/*/report", "/boards/*/*/poll/edit",
            "/boards/*/*/giveaway/edit", "/messages/write"), HttpMethod.GET);
    private final RequestMatcher open;

    public SiteRestrictionFilter(SiteRestrictions restrictions, SecurityProblemWriter problems, List<OpenWhileReadOnly> open) {
        this.restrictions = restrictions;
        this.problems = problems;
        this.open = matcher(open.stream().flatMap(addresses -> addresses.paths().stream()), null);
    }

    private static RequestMatcher matcher(Stream<String> patterns, HttpMethod method) {
        return new OrRequestMatcher(patterns
                .map(pattern -> (RequestMatcher) (method == null ? PATHS.matcher(pattern) : PATHS.matcher(method, pattern))).toList());
    }

    /** Runs once the request's account is known and before any filter that signs in. */
    public OncePerRequestFilter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return AdminArea.contains(AdminArea.path(request));
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                if (signingIn.matches(request) && !loginPage.matches(request) && restrictions.memberSignInClosed()) {
                    if (PageErrors.asksForPage(request)) {
                        response.sendRedirect(request.getContextPath() + AccountKind.MEMBER.loginPage());
                    } else {
                        refuse(request, response, SiteRestrictions.SIGN_IN_CLOSED, ProblemCode.SIGN_IN_CLOSED);
                    }
                } else if (writes(request) && !administrator() && restrictions.readOnly()) {
                    if (PageErrors.asksForPage(request)) {
                        PageErrors.say(request, SiteRestrictions.READ_ONLY, restrictions.reason());
                        response.sendError(HttpServletResponse.SC_FORBIDDEN);
                    } else {
                        refuse(request, response, SiteRestrictions.READ_ONLY, ProblemCode.READ_ONLY);
                    }
                } else {
                    chain.doFilter(request, response);
                }
            }
        };
    }

    private boolean writes(HttpServletRequest request) {
        return READS.contains(request.getMethod()) ? writingForms.matches(request) : !open.matches(request);
    }

    private static boolean administrator() {
        return AccountKind.ADMINISTRATOR.matches(SecurityContextHolder.getContext().getAuthentication());
    }

    private void refuse(HttpServletRequest request, HttpServletResponse response, String refusal, String code) throws IOException {
        problems.write(request, response, HttpStatus.FORBIDDEN, restrictions.said(refusal), Map.of(ProblemCode.NAME, code));
    }
}
