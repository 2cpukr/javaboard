package com.javaboard.security.app;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.app.AppLoginRequest;
import com.javaboard.dto.app.AppSignInView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.AccountKind;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.LastLoginSuccessHandler;
import com.javaboard.security.LockPeriod;
import com.javaboard.security.SessionSignIn;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.SignInDetails;
import com.javaboard.security.SignedInWith;
import com.javaboard.security.SignInLockedException;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.security.social.SocialSignInRecorder;
import com.javaboard.service.app.AppMembers;
import com.javaboard.service.app.AppSessionService;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.LastLoginService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Signs a member in to the app with username and password, through the same check as the member sign-in page:
 * the sign-in attempt limits, members only (an administrator account fails like a wrong password), the failure and
 * success audit ({@code LOGIN_SUCCESS} with {@code client=app}), the last login and the daily sign-in points. Also
 * gives tokens to a member who just signed up in the app, by username or with an SNS account, and to one whose SNS
 * sign-in in the app's browser handed over a code ({@link AppHandoff}; that sign-in was recorded when it finished).
 */
@Component
public class AppSignIn {

    /** The address recorded with refused attempts (a fixed path, never the raw request). */
    public static final String PATH = "/api/v1/auth/login";
    static final String BAD_CREDENTIALS = "아이디 또는 비밀번호가 올바르지 않습니다.";

    private final AuthenticationProvider passwordCheck;
    private final SecurityFailureAuditor failures;
    private final LastLoginService lastLogins;
    private final AuditRecorder audit;
    private final AppSessionService sessions;
    private final AppMembers members;
    private final SessionSignIn accounts;
    private final SocialSignInRecorder socialSignIns;

    public AppSignIn(AuthenticationProvider passwordCheck, SecurityFailureAuditor failures, LastLoginService lastLogins,
                     AuditRecorder audit, AppSessionService sessions, AppMembers members, SessionSignIn accounts,
                     SocialSignInRecorder socialSignIns) {
        this.passwordCheck = passwordCheck;
        this.failures = failures;
        this.lastLogins = lastLogins;
        this.audit = audit;
        this.sessions = sessions;
        this.members = members;
        this.accounts = accounts;
        this.socialSignIns = socialSignIns;
    }

    public AppSignInView signIn(AppLoginRequest login, HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        var attempt = UsernamePasswordAuthenticationToken.unauthenticated(login.username().strip(), login.password());
        attempt.setDetails(SignInDetails.source(AccountKind.MEMBER).buildDetails(request));
        DatabaseUserPrincipal principal;
        try {
            var result = passwordCheck.authenticate(attempt);
            if (result == null || !(result.getPrincipal() instanceof DatabaseUserPrincipal signedIn)) {
                throw new BusinessException(HttpStatus.UNAUTHORIZED, BAD_CREDENTIALS);
            }
            principal = signedIn;
        } catch (AuthenticationException refused) {
            failures.signInFailure(request, PATH, refused, login.username());
            if (refused instanceof SignInLockedException locked) {
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, LockPeriod.message(String.valueOf(locked.minutesLeft())));
            }
            throw new BusinessException(HttpStatus.UNAUTHORIZED, BAD_CREDENTIALS);
        }
        LastLoginSuccessHandler.record(lastLogins, audit, request, principal, AuditAction.LOGIN_SUCCESS, "client=app");
        return issue(principal, SignedInWith.USERNAME, login.deviceName(), request);
    }

    /** Signs in a member who just signed up in the app, recorded like a password sign-in. */
    public AppSignInView signUp(Long userId, String deviceName, HttpServletRequest request) {
        var principal = member(userId);
        LastLoginSuccessHandler.record(lastLogins, audit, request, principal, AuditAction.LOGIN_SUCCESS, "client=app, signup");
        return issue(principal, SignedInWith.USERNAME, deviceName, request);
    }

    /** Signs in a member who just signed up with an SNS account in the app, or linked it, recorded like any SNS sign-in. */
    public AppSignInView social(Long userId, SocialProfile profile, String deviceName, HttpServletRequest request) {
        var principal = member(userId);
        socialSignIns.record(request, principal, profile, true);
        return issue(principal, profile.provider(), deviceName, request);
    }

    /** Tokens for the member an SNS sign-in code was traded for (the sign-in was recorded when it finished). */
    public AppSignInView handedOver(Long userId, String method, String deviceName, HttpServletRequest request) {
        return issue(member(userId), method, deviceName, request);
    }

    /** The account while it may still sign in to the app: an enabled member (an administrator that is also a member signs in as a member), never an administrator only. */
    private DatabaseUserPrincipal member(Long userId) {
        return accounts.principal(userId).map(DatabaseUserPrincipal::forMemberSide)
                .filter(principal -> principal.isEnabled() && principal.getAdminUserId() == null)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "이 계정으로는 로그인할 수 없습니다."));
    }

    private AppSignInView issue(DatabaseUserPrincipal principal, String method, String deviceName, HttpServletRequest request) {
        var tokens = sessions.signIn(principal.getUserId(), method, deviceName, request.getRemoteAddr(),
                SecurityFailureAuditor.userAgent(request));
        return new AppSignInView(tokens, members.of(principal.getUserId()).orElseThrow());
    }
}
