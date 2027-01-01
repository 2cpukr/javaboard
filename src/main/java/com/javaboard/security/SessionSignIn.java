package com.javaboard.security;

import com.javaboard.repository.member.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Signs a browser in as an account without a password check, for sign-ins proven another way (an SNS provider), and
 * refreshes the signed-in account after it changed (a new username). The session ends up exactly like after a form
 * login: a {@link DatabaseUserPrincipal}, a new session id, the password fingerprint {@link SessionAccountGuard}
 * checks, and kept for long when the member ticked "로그인 유지" ({@link KeepSignedIn}).
 */
@Component
public class SessionSignIn {

    private final UserRepository userRepository;
    private final DatabaseUserDetailsService userDetailsService;
    private final SessionAccountGuard sessionAccountGuard;
    private final KeepSignedIn keepSignedIn;
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();
    private final SecurityContextHolderStrategy holder = SecurityContextHolder.getContextHolderStrategy();

    public SessionSignIn(UserRepository userRepository, DatabaseUserDetailsService userDetailsService,
                         SessionAccountGuard sessionAccountGuard, KeepSignedIn keepSignedIn) {
        this.userRepository = userRepository;
        this.userDetailsService = userDetailsService;
        this.sessionAccountGuard = sessionAccountGuard;
        this.keepSignedIn = keepSignedIn;
    }

    /** The account as it would sign in now, or empty when it no longer exists. Check {@code isEnabled()} (ACTIVE). */
    public Optional<DatabaseUserPrincipal> principal(Long userId) {
        return userRepository.findById(userId)
                .map(user -> (DatabaseUserPrincipal) userDetailsService.loadUserByUsername(user.getUsername()));
    }

    /** Signs the browser in as {@code principal} with a new session id (no session fixation). */
    public void signIn(HttpServletRequest request, HttpServletResponse response, DatabaseUserPrincipal principal) {
        request.getSession(true);
        request.changeSessionId();
        save(request, response, principal);
        sessionAccountGuard.remember(request, principal.getUserId());
        keepSignedIn.onSocialSignIn(request);
    }

    /** {@link #signIn} of the member who was signed in here and only went to an SNS and back. */
    public void signBackIn(HttpServletRequest request, HttpServletResponse response, DatabaseUserPrincipal principal) {
        signIn(request, response, principal);
        keepSignedIn.goOn(request);
    }

    /**
     * For a sign-in this browser only carries for the member app: what the SNS said about the person ends with this
     * request, and whoever is signed in on the site here stays so.
     */
    public void leaveAsItWas(HttpServletRequest request) {
        holder.setContext(holder.createEmptyContext());
        keepSignedIn.goOn(request);
    }

    /** {@link #principal} as it signs in on the member side ({@link DatabaseUserPrincipal#forMemberSide}). */
    public Optional<DatabaseUserPrincipal> memberPrincipal(Long userId) {
        return principal(userId).map(DatabaseUserPrincipal::forMemberSide);
    }

    /**
     * Replaces the signed-in principal with the account's current state, keeping the session (e.g. a new username).
     * A member-side session of an administrator that is also a member stays a member one.
     */
    public void refresh(HttpServletRequest request, HttpServletResponse response, Long userId) {
        var current = holder.getContext().getAuthentication();
        boolean memberSide = current == null || !(current.getPrincipal() instanceof DatabaseUserPrincipal signedIn)
                || signedIn.getAdminUserId() == null;
        (memberSide ? memberPrincipal(userId) : principal(userId)).ifPresent(principal -> save(request, response, principal));
    }

    /** Leaves the browser signed out (the session itself stays, with anything else it holds). */
    public void signOut(HttpServletRequest request, HttpServletResponse response) {
        var empty = holder.createEmptyContext();
        holder.setContext(empty);
        contextRepository.saveContext(empty, request, response);
    }

    private void save(HttpServletRequest request, HttpServletResponse response, DatabaseUserPrincipal principal) {
        var context = holder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        holder.setContext(context);
        contextRepository.saveContext(context, request, response);
    }
}
