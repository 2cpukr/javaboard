package com.javaboard.security;

import com.javaboard.repository.member.SessionAccount;

import com.javaboard.domain.common.Sha256;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.restriction.SiteRestrictions;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Re-checks the account behind every signed-in session request with one query, and
 * <ul>
 *   <li>ends the session once the account's password changes or the account stops being ACTIVE (blocked or
 *       withdrawn), for administrators and members alike;</li>
 *   <li>passes on whether the account is still an active administrator, which
 *       {@link DatabaseAdminAuthorizationManager} reads through {@link #checkedAdminAccess} instead of asking the
 *       database again.</li>
 * </ul>
 * While members may not sign in ({@link SiteRestrictions#memberSignInClosed}) a member's request goes on as a visitor's;
 * the session stays, so they are signed in again once it is over.
 * <p>
 * At sign-in the session keeps a fingerprint (SHA-256) of the user's password hash; every later request made
 * with that session compares it with the current hash in the database. When they differ, the session is
 * invalidated and the request continues unauthenticated, so pages redirect to the login form and APIs answer 401.
 * It works with any session store because it relies only on a session attribute. The page scripts, styles and
 * public images ({@code GET /admin/*-ui/**}, {@code /site-ui/**}, banner and icon images) skip the check to spare the
 * session and account queries per file; a stale session can still load them, but cannot act.
 */
@Component
public class SessionAccountGuard {

    // Session attribute names are fixed strings, not derived from the class name: sessions are stored in the
    // database, so renaming the class must not sign everybody out.
    static final String FINGERPRINT_ATTRIBUTE = "javaboard.session.PASSWORD_FINGERPRINT";
    static final String PENDING_FINGERPRINT_ATTRIBUTE = "javaboard.session.PENDING_PASSWORD_FINGERPRINT";
    /** Request attribute: whether the session's user is still an active administrator, set after a passed check. */
    private static final String ADMIN_ACCESS_ATTRIBUTE = SessionAccountGuard.class.getName() + ".ADMIN_ACCESS";
    /**
     * Files that hold nothing of an account: the admin page scripts (src/main/resources/static/admin/*-ui/), and the
     * site's styles, scripts and public images, which every visitor may load.
     */
    private static final RequestMatcher STATIC_RESOURCES = new OrRequestMatcher(
            Stream.of("/admin/*-ui/**", "/site-ui/**", "/site-images/*", "/popup-images/*",
                            "/level-icons/*", "/site-icons/*")
                    .map(pattern -> (RequestMatcher) PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, pattern))
                    .toList());
    /** Where the session keeps a form sign-in; a signed-in session without a fingerprint is ended. */
    private static final String SESSION_CONTEXT_ATTRIBUTE =
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
    private static final Logger log = LoggerFactory.getLogger(SessionAccountGuard.class);

    private final UserRepository userRepository;
    private final SiteRestrictions restrictions;

    public SessionAccountGuard(UserRepository userRepository, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.userRepository = userRepository;
    }

    /**
     * Wraps a login success handler so the new session remembers the password fingerprint first. When it cannot be
     * stored, the sign-in is undone and handed to {@code onFailure}: a session without a fingerprint could not be ended
     * by a later password change.
     */
    public AuthenticationSuccessHandler rememberOnLogin(AuthenticationSuccessHandler delegate,
                                                        AuthenticationFailureHandler onFailure) {
        return (request, response, authentication) -> {
            if (authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) {
                try {
                    remember(request, principal.getUserId());
                } catch (RuntimeException e) {
                    log.warn("Could not remember the password fingerprint for user id {}; sign-in undone",
                            principal.getUserId(), e);
                    var session = request.getSession(false);
                    if (session != null) {
                        try {
                            session.invalidate();
                        } catch (IllegalStateException alreadyInvalidated) {
                            // Nothing left to undo.
                        }
                    }
                    SecurityContextHolder.clearContext();
                    onFailure.onAuthenticationFailure(request, response,
                            new AuthenticationServiceException("Sign-in could not be completed", e));
                    return;
                }
            }
            delegate.onAuthenticationSuccess(request, response, authentication);
        };
    }

    /**
     * Makes the request's session remember the user's password fingerprint, so a later password change ends it.
     * Every sign-in calls this (form login through {@link #rememberOnLogin}, SNS sign-in through {@link SessionSignIn}).
     * An account without a password (SNS sign-up) has the fingerprint of {@code ""}; setting a password changes it.
     */
    public void remember(HttpServletRequest request, Long userId) {
        var hash = userRepository.findPasswordHashById(userId)
                .orElseThrow(() -> new IllegalStateException("The signed-in user no longer exists"));
        request.getSession().setAttribute(FINGERPRINT_ATTRIBUTE, fingerprint(hash));
        SignedInBrowser.remember(request, request.getSession());
    }

    /**
     * Keeps the current session signed in after its own user changed the password (e.g. a super admin editing
     * their own account), while every other session of that user is ended on its next request.
     */
    public void refreshCurrentSession(Long userId, String newPasswordHash) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return;
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        HttpSession session = attributes.getRequest().getSession(false);
        if (session == null || authentication == null
                || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)
                || !userId.equals(principal.getUserId())) {
            return;
        }
        var newFingerprint = fingerprint(newPasswordHash);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            setQuietly(session, FINGERPRINT_ATTRIBUTE, newFingerprint);
            return;
        }
        // Until the change commits, this session accepts the new password as well as the old one, so a parallel
        // request that already sees the committed hash does not sign the editor out. After commit the new one
        // becomes the session's password; after a rollback the old one stays.
        setQuietly(session, PENDING_FINGERPRINT_ATTRIBUTE, newFingerprint);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    setQuietly(session, FINGERPRINT_ATTRIBUTE, newFingerprint);
                }
                setQuietly(session, PENDING_FINGERPRINT_ATTRIBUTE, null);
            }
        });
    }

    private static void setQuietly(HttpSession session, String name, Object value) {
        try {
            if (value == null) {
                session.removeAttribute(name);
            } else {
                session.setAttribute(name, value);
            }
        } catch (IllegalStateException alreadyInvalidated) {
            // The session ended in the meantime; nothing to keep.
        }
    }

    /** The filter that checks each request made with a signed-in session. */
    public OncePerRequestFilter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                // The page scripts change nothing, so they skip the database check.
                return isStaticResource(request);
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                check(request);
                chain.doFilter(request, response);
            }
        };
    }

    /**
     * Whether the account's administrator role changed since this session signed in (a super administrator changed
     * it on the admin screen): an admin session under the old role, or a member session of an account that is now an
     * administrator only. Such a session ends, so the next sign-in carries the new role.
     */
    static boolean roleChanged(DatabaseUserPrincipal principal, SessionAccount account) {
        var role = account.adminRole();
        if (role == null) {
            return false;
        }
        if (principal.getAdminUserId() != null) {
            return principal.getAuthorities().stream().noneMatch(granted -> role.authority().equals(granted.getAuthority()));
        }
        return !role.alsoMember();
    }

    private void check(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)) {
            return;
        }
        if (principal.getAdminUserId() == null && restrictions.memberSignInClosed()) {
            SecurityContextHolder.clearContext();
            return;
        }
        try {
            var remembered = session.getAttribute(FINGERPRINT_ATTRIBUTE);
            if (remembered == null && session.getAttribute(SESSION_CONTEXT_ATTRIBUTE) == null) {
                // Signed in by this request alone, not by the session: nothing to compare.
                return;
            }
            // A signed-in session without a fingerprint never matches below, so it is ended rather than trusted.
            // Empty once the account is no longer ACTIVE (blocked, withdrawn or deleted), which also ends the session.
            var account = userRepository.findActiveSessionAccount(principal.getUserId());
            var current = account.map(found -> fingerprint(found.passwordHash()));
            if (current.isPresent() && (current.get().equals(remembered)
                    || current.get().equals(session.getAttribute(PENDING_FINGERPRINT_ATTRIBUTE)))
                    && !roleChanged(principal, account.get())) {
                // The same row answers the administrator check, so DatabaseAdminAuthorizationManager need not ask again.
                var adminUserId = account.get().activeAdminUserId();
                rememberAdminAccess(request, adminUserId != null && adminUserId.equals(principal.getAdminUserId()));
                CheckedAccount.remember(request, principal.getUserId(), account.get());
                SignedInBrowser.remember(request, session);
                return;
            }
            session.invalidate();
        } catch (IllegalStateException alreadyInvalidated) {
            // A parallel request of the same browser ended this session first; treat this one as signed out too.
        }
        SecurityContextHolder.clearContext();
    }

    /**
     * Whether this request's session check found the user to be an active administrator; empty when the check did not
     * run (no session, static files), so the caller must ask the database itself.
     */
    static Optional<Boolean> checkedAdminAccess(HttpServletRequest request) {
        return request.getAttribute(ADMIN_ACCESS_ATTRIBUTE) instanceof Boolean checked ? Optional.of(checked) : Optional.empty();
    }

    static void rememberAdminAccess(HttpServletRequest request, boolean adminAccess) {
        request.setAttribute(ADMIN_ACCESS_ATTRIBUTE, adminAccess);
    }

    /** Only GET requests under the static resource folders, decided by path rather than by file extension. */
    static boolean isStaticResource(HttpServletRequest request) {
        return STATIC_RESOURCES.matches(request);
    }

    /** The SHA-256 of a password hash, kept by sessions and app sign-ins to notice a password change. */
    public static String fingerprint(String passwordHash) {
        return Sha256.hex(passwordHash);
    }
}
