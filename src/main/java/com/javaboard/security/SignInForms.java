package com.javaboard.security;

import com.javaboard.security.otp.OtpSignIn;

import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.LastLoginService;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.FormLoginConfigurer;
import org.springframework.security.config.annotation.web.configurers.LogoutConfigurer;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The sign-in form, logout and login redirect of each {@link AccountKind}'s security chain (admin pages and the
 * rest of the site), built the same way for both: attempts carry the page's kind ({@link SignInDetails}); success
 * may stop at the OTP step ({@link OtpSignIn}), then records the last login and its audit, remembers the password fingerprint and lands on the kind's home page;
 * failures are audited and come back to the kind's own login page.
 */
@Component
public class SignInForms {

    private final SecurityFailureAuditor auditor;
    private final LastLoginService lastLoginService;
    private final AuditRecorder auditRecorder;
    private final SessionAccountGuard sessionAccountGuard;
    private final OtpSignIn otpSignIn;
    private final KeepSignedIn keepSignedIn;
    private final LoginAttemptLimiter limiter;
    private final MemberSignOut memberSignOut;

    public SignInForms(SecurityFailureAuditor auditor, LastLoginService lastLoginService, AuditRecorder auditRecorder,
                       SessionAccountGuard sessionAccountGuard, OtpSignIn otpSignIn,
                       KeepSignedIn keepSignedIn, LoginAttemptLimiter limiter, MemberSignOut memberSignOut) {
        this.keepSignedIn = keepSignedIn;
        this.limiter = limiter;
        this.memberSignOut = memberSignOut;
        this.auditor = auditor;
        this.lastLoginService = lastLoginService;
        this.auditRecorder = auditRecorder;
        this.sessionAccountGuard = sessionAccountGuard;
        this.otpSignIn = otpSignIn;
    }

    public Customizer<FormLoginConfigurer<HttpSecurity>> form(AccountKind kind) {
        var failure = auditor.formLogin(kind.loginPage(), backToLoginPage(kind));
        // A sign-in whose session cannot remember the password fingerprint fails like a bad password.
        // Accounts that must use OTP stop at the OTP page; the rest of the sign-in runs after the code.
        var landing = new LastLoginSuccessHandler(lastLoginService, auditRecorder, kind.loginAudit(),
                new LandingPageSuccessHandler());
        var signedIn = sessionAccountGuard.rememberOnLogin(otpSignIn.gate(kind,
                kind == AccountKind.MEMBER ? landing : keepSignedIn.notKept(AdminSignInTimes.noting(lastLoginService, landing))), failure);
        // Members may ask to stay signed in on this browser ("로그인 유지"); administrators are never offered it.
        var success = kind == AccountKind.MEMBER ? keepSignedIn.onLogin(signedIn) : signedIn;
        return form -> form
                .loginPage(kind.loginPage())
                .authenticationDetailsSource(SignInDetails.source(kind))
                .successHandler(success)
                .failureHandler(failure)
                .permitAll();
    }

    /** Back to the kind's login page, whose address says what to tell: refused attempts (too many failures) with the time left. */
    private AuthenticationFailureHandler backToLoginPage(AccountKind kind) {
        var redirects = new DefaultRedirectStrategy();
        return (request, response, exception) -> {
            var page = switch (exception) {
                case SignInLockedException locked -> kind.lockedUrl(locked.minutesLeft());
                case LockedException _ -> kind.lockedUrl();
                default -> kind == AccountKind.MEMBER ? memberFailurePage(request) : kind.failureUrl();
            };
            redirects.sendRedirect(request, response, kind == AccountKind.MEMBER ? withReturn(request, page) : page);
        };
    }

    /**
     * On the member login page nobody runs into the lock unwarned: the last failures before it say how many are left
     * ({@link LockPeriod#warning}), and the one that locks says so at once.
     */
    private String memberFailurePage(HttpServletRequest request) {
        var username = request.getParameter(UsernamePasswordAuthenticationFilter.SPRING_SECURITY_FORM_USERNAME_KEY);
        var address = request.getRemoteAddr();
        var locked = limiter.lockRemaining(username, address);
        if (locked.isPresent()) {
            return AccountKind.MEMBER.lockedUrl(LockPeriod.minutes(locked.get()));
        }
        var warning = limiter.warning(username, address);
        return warning.triesLeft() > LockPeriod.WARN_AT ? AccountKind.MEMBER.failureUrl()
                : AccountKind.MEMBER.failureUrl(warning.triesLeft(), LockPeriod.minutes(warning.nextLock()));
    }

    /** The page to come back to stays in the address, so going back in the browser once signed in leads there, not home. */
    private static String withReturn(HttpServletRequest request, String page) {
        return LandingPageSuccessHandler.pendingReturn(request)
                .map(next -> page + "&next=" + URLEncoder.encode(next, StandardCharsets.UTF_8)).orElse(page);
    }

    public Customizer<LogoutConfigurer<HttpSecurity>> logout(AccountKind kind) {
        return logout -> {
            logout.logoutUrl(kind.logoutUrl());
            if (kind == AccountKind.MEMBER) {
                logout.logoutSuccessHandler(memberSignOut);
            } else {
                logout.logoutSuccessUrl(kind.loginPage() + "?logout");
            }
        };
    }

    /** Sends a browser that is not signed in to the kind's login page (audited as a refused request). */
    public AuthenticationEntryPoint loginPage(AccountKind kind) {
        return auditor.entryPoint(new ReturningLoginEntryPoint(kind));
    }

    /**
     * Sends a visitor to the members' login page from a page whose link everyone sees (the rankings). Pressing it is no
     * attempt at anything, so nothing is audited.
     */
    public AuthenticationEntryPoint askToSignIn() {
        return new ReturningLoginEntryPoint(AccountKind.MEMBER);
    }

    /** Sends a browser signed in as somebody else than an administrator there too (the refusal is already audited). */
    public AccessDeniedHandler notAdministrator(RequestMatcher pageRequests, AccessDeniedHandler delegate) {
        return new NotAdministratorHandler(pageRequests, new ReturningLoginEntryPoint(AccountKind.ADMINISTRATOR), delegate);
    }

    /**
     * The kind's login page with {@code ?next=}: the page that was asked for (GET), or the page the visitor was on when
     * a button there needed a sign-in (other methods, from a Referer of this site), so signing in comes back to it
     * (the login page's controller checks the address). An admin page says so only when it is not the one administrators
     * land on anyway. Nothing is kept on the server until the login page opens.
     */
    private static final class ReturningLoginEntryPoint extends LoginUrlAuthenticationEntryPoint {

        private final AccountKind kind;

        ReturningLoginEntryPoint(AccountKind kind) {
            super(kind.loginPage());
            this.kind = kind;
        }

        @Override
        protected String determineUrlToUseForThisRequest(HttpServletRequest request, HttpServletResponse response,
                                                         AuthenticationException exception) {
            var next = "GET".equals(request.getMethod()) ? asked(request) : PageBefore.of(request).orElse(null);
            return next == null || kind == AccountKind.ADMINISTRATOR && !LandingPageSuccessHandler.worthReturningAdmin(next)
                    ? getLoginFormUrl()
                    : getLoginFormUrl() + "?next=" + URLEncoder.encode(next, StandardCharsets.UTF_8);
        }

        private static String asked(HttpServletRequest request) {
            var path = request.getRequestURI().substring(request.getContextPath().length());
            return request.getQueryString() == null ? path : path + "?" + request.getQueryString();
        }
    }
}
