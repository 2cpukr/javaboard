package com.javaboard.security;

import com.javaboard.repository.member.SessionAccount;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.restriction.SiteRestrictions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SessionAccountGuardUnitTest {

    private static final long USER_ID = 11L;

    private final UserRepository userRepository = mock(UserRepository.class);
    private final SessionAccountGuard guard = new SessionAccountGuard(userRepository, mock(SiteRestrictions.class));

    @AfterEach
    void reset() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void aSessionEndedByAParallelRequestSignsThisRequestOutInsteadOfFailing() {
        when(userRepository.findActiveSessionAccount(USER_ID)).thenReturn(Optional.of(new SessionAccount("$2a$new", 2L)));
        var session = new MockHttpSession() {
            @Override
            public Object getAttribute(String name) {
                throw new IllegalStateException("getAttribute: Session already invalidated");
            }
        };
        var request = new MockHttpServletRequest("GET", "/admin/dashboard");
        request.setSession(session);
        signIn();

        assertThatCode(() -> guard.filter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain()))
                .doesNotThrowAnyException();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void staticFilesSkipTheDatabaseCheck() throws Exception {
        var request = new MockHttpServletRequest("GET", "/admin/common-ui/notice.js");
        request.setSession(new MockHttpSession());
        signIn();

        guard.filter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        verifyNoInteractions(userRepository);
        assertThat(isStatic("GET", "/admin/members-ui/members.js")).isTrue();
        assertThat(isStatic("GET", "/admin/common-ui/notice.js")).isTrue();
        // Decided by location, not by a file extension anyone can append to a URL.
        assertThat(isStatic("GET", "/admin/members")).isFalse();
        assertThat(isStatic("GET", "/admin/logo.svg")).isFalse();
        assertThat(isStatic("PUT", "/api/admin/settings/site.logo.svg")).isFalse();
        assertThat(isStatic("GET", "/api/admin/members-ui/x.js")).isFalse();
        assertThat(isStatic("POST", "/admin/members-ui/members.js")).isFalse();
    }

    @Test
    void aStaleSessionIsCheckedEvenWhenTheUrlEndsLikeAFile() throws Exception {
        when(userRepository.findActiveSessionAccount(USER_ID)).thenReturn(Optional.of(new SessionAccount("$2a$new", 2L)));
        var session = new MockHttpSession();
        session.setAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE, SessionAccountGuard.fingerprint("$2a$old"));
        var request = new MockHttpServletRequest("PUT", "/api/admin/settings/site.logo.svg");
        request.setSession(session);
        signIn();

        guard.filter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void ownPasswordChangeRefreshesTheSessionOnlyAfterCommit() {
        var session = new MockHttpSession();
        session.setAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE, SessionAccountGuard.fingerprint("$2a$old"));
        var request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        signIn();
        TransactionSynchronizationManager.initSynchronization();

        guard.refreshCurrentSession(USER_ID, "$2a$new");
        assertThat(session.getAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE))
                .as("not before commit").isEqualTo(SessionAccountGuard.fingerprint("$2a$old"));
        assertThat(session.getAttribute(SessionAccountGuard.PENDING_FINGERPRINT_ATTRIBUTE))
                .isEqualTo(SessionAccountGuard.fingerprint("$2a$new"));

        complete(TransactionSynchronization.STATUS_COMMITTED);
        assertThat(session.getAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE))
                .isEqualTo(SessionAccountGuard.fingerprint("$2a$new"));
        assertThat(session.getAttribute(SessionAccountGuard.PENDING_FINGERPRINT_ATTRIBUTE)).isNull();
    }

    @Test
    void aRolledBackPasswordChangeKeepsTheOldFingerprint() {
        var session = sessionWithOldFingerprint();
        TransactionSynchronizationManager.initSynchronization();

        guard.refreshCurrentSession(USER_ID, "$2a$new");
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(session.getAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE))
                .isEqualTo(SessionAccountGuard.fingerprint("$2a$old"));
        assertThat(session.getAttribute(SessionAccountGuard.PENDING_FINGERPRINT_ATTRIBUTE)).isNull();
    }

    @Test
    void aParallelRequestDuringYourOwnChangeKeepsTheSession() throws Exception {
        var session = sessionWithOldFingerprint();
        TransactionSynchronizationManager.initSynchronization();
        guard.refreshCurrentSession(USER_ID, "$2a$new");
        TransactionSynchronizationManager.clearSynchronization();
        RequestContextHolder.resetRequestAttributes();

        // The new hash is already committed, but afterCompletion has not run for the editing request yet.
        when(userRepository.findActiveSessionAccount(USER_ID)).thenReturn(Optional.of(new SessionAccount("$2a$new", 2L)));
        var parallel = new MockHttpServletRequest("GET", "/admin/dashboard");
        parallel.setSession(session);
        guard.filter().doFilter(parallel, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(session.isInvalid()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void anotherUsersPasswordChangeLeavesTheEditorsSessionAlone() {
        var session = new MockHttpSession();
        session.setAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE, "editor");
        var request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        signIn();

        guard.refreshCurrentSession(USER_ID + 1, "$2a$other");

        assertThat(session.getAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE)).isEqualTo("editor");
    }

    @Test
    void aSignedInSessionWithoutAFingerprintIsEndedInsteadOfTrusted() throws Exception {
        when(userRepository.findActiveSessionAccount(USER_ID)).thenReturn(Optional.of(new SessionAccount("$2a$new", 2L)));
        var session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl());
        var request = new MockHttpServletRequest("GET", "/admin/dashboard");
        request.setSession(session);
        signIn();

        guard.filter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void aRequestSignedInByItselfIsLeftToItsOwnPasswordCheck() throws Exception {
        var session = new MockHttpSession();
        var request = new MockHttpServletRequest("GET", "/api/admin/site-settings");
        request.setSession(session);
        signIn();

        guard.filter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(session.isInvalid()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        verifyNoInteractions(userRepository);
    }

    @Test
    void aSignInWhoseFingerprintCannotBeStoredIsUndone() throws Exception {
        when(userRepository.findPasswordHashById(USER_ID)).thenThrow(new IllegalStateException("database unavailable"));
        var session = new MockHttpSession();
        var request = new MockHttpServletRequest("POST", "/login");
        request.setSession(session);
        signIn();
        var succeeded = new AtomicBoolean();
        var failure = new AtomicReference<AuthenticationException>();

        guard.rememberOnLogin((req, res, auth) -> succeeded.set(true), (req, res, e) -> failure.set(e))
                .onAuthenticationSuccess(request, new MockHttpServletResponse(),
                        SecurityContextHolder.getContext().getAuthentication());

        assertThat(succeeded).isFalse();
        assertThat(failure.get()).isInstanceOf(AuthenticationServiceException.class);
        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void aPassedCheckTellsTheAdministratorCheckWhatTheSameQueryFound() throws Exception {
        for (var adminUserId : new Long[] {2L, null, 99L}) {
            when(userRepository.findActiveSessionAccount(USER_ID)).thenReturn(Optional.of(new SessionAccount("$2a$new", adminUserId)));
            var session = new MockHttpSession();
            session.setAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE, SessionAccountGuard.fingerprint("$2a$new"));
            var request = new MockHttpServletRequest("GET", "/admin/dashboard");
            request.setSession(session);
            signIn();

            guard.filter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

            // signIn() uses administrator id 2.
            assertThat(SessionAccountGuard.checkedAdminAccess(request)).hasValue(Long.valueOf(2L).equals(adminUserId));
        }
    }

    private MockHttpSession sessionWithOldFingerprint() {
        var session = new MockHttpSession();
        session.setAttribute(SessionAccountGuard.FINGERPRINT_ATTRIBUTE, SessionAccountGuard.fingerprint("$2a$old"));
        var request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        signIn();
        return session;
    }

    private static void complete(int status) {
        TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCompletion(status));
    }

    private static boolean isStatic(String method, String path) {
        return SessionAccountGuard.isStaticResource(new MockHttpServletRequest(method, path));
    }

    private static void signIn() {
        var principal = new DatabaseUserPrincipal(USER_ID, 2L, "someone", "{noop}x", true, List.of());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
    }
}
