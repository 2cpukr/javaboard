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
import org.springframework.security.web.authentication.ExceptionMappingAuthenticationFailureHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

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

    public SignInForms(SecurityFailureAuditor auditor, LastLoginService lastLoginService, AuditRecorder auditRecorder,
                       SessionAccountGuard sessionAccountGuard, OtpSignIn otpSignIn,
                       KeepSignedIn keepSignedIn) {
        this.keepSignedIn = keepSignedIn;
        this.auditor = auditor;
        this.lastLoginService = lastLoginService;
        this.auditRecorder = auditRecorder;
        this.sessionAccountGuard = sessionAccountGuard;
        this.otpSignIn = otpSignIn;
    }

    public Customizer<FormLoginConfigurer<HttpSecurity>> form(AccountKind kind) {
        // Refused attempts (too many failures) get their own message on the login page, with the time left.
        var failureRedirect = new LockAwareFailureHandler(kind);
        failureRedirect.setDefaultFailureUrl(kind.failureUrl());
        failureRedirect.setExceptionMappings(Map.of(LockedException.class.getName(), kind.lockedUrl()));
        var failure = auditor.formLogin(kind.loginPage(), failureRedirect);
        // A sign-in whose session cannot remember the password fingerprint fails like a bad password.
        // Accounts that must use OTP stop at the OTP page; the rest of the sign-in runs after the code.
        var signedIn = sessionAccountGuard.rememberOnLogin(otpSignIn.gate(kind, new LastLoginSuccessHandler(lastLoginService,
                auditRecorder, kind.loginAudit(), new LandingPageSuccessHandler())), failure);
        // Members may ask to stay signed in on this browser ("로그인 유지"); administrators are never offered it.
        var success = kind == AccountKind.MEMBER ? keepSignedIn.onLogin(signedIn) : signedIn;
        return form -> form
                .loginPage(kind.loginPage())
                .authenticationDetailsSource(SignInDetails.source(kind))
                .successHandler(success)
                .failureHandler(failure)
                .permitAll();
    }

    /** Adds the lock's remaining minutes to the locked page address; other failures map as configured. */
    private static final class LockAwareFailureHandler extends ExceptionMappingAuthenticationFailureHandler {

        private final AccountKind kind;

        LockAwareFailureHandler(AccountKind kind) {
            this.kind = kind;
        }

        @Override
        public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                            AuthenticationException exception) throws IOException, ServletException {
            if (exception instanceof SignInLockedException locked) {
                saveException(request, exception);
                getRedirectStrategy().sendRedirect(request, response, kind.lockedUrl(locked.minutesLeft()));
                return;
            }
            super.onAuthenticationFailure(request, response, exception);
        }
    }

    public Customizer<LogoutConfigurer<HttpSecurity>> logout(AccountKind kind) {
        return logout -> logout.logoutUrl(kind.logoutUrl()).logoutSuccessUrl(kind.logoutSuccessUrl());
    }

    /** Sends a browser that is not signed in to the kind's login page (audited as a refused request). */
    public AuthenticationEntryPoint loginPage(AccountKind kind) {
        return auditor.entryPoint(kind == AccountKind.MEMBER ? new ReturningLoginEntryPoint(kind.loginPage())
                : new LoginUrlAuthenticationEntryPoint(kind.loginPage()));
    }

    /**
     * The member login page with {@code ?next=}: the page that was asked for (GET), or the page the visitor was on when
     * a button there needed a sign-in (other methods, from a Referer of this site), so signing in comes back to it
     * ({@code LoginPageController} checks the address). Nothing is kept on the server until the login page opens.
     */
    private static final class ReturningLoginEntryPoint extends LoginUrlAuthenticationEntryPoint {

        ReturningLoginEntryPoint(String loginPage) {
            super(loginPage);
        }

        @Override
        protected String determineUrlToUseForThisRequest(HttpServletRequest request, HttpServletResponse response,
                                                         AuthenticationException exception) {
            var next = "GET".equals(request.getMethod()) ? asked(request) : cameFrom(request);
            return next == null ? getLoginFormUrl()
                    : getLoginFormUrl() + "?next=" + URLEncoder.encode(next, StandardCharsets.UTF_8);
        }

        private static String asked(HttpServletRequest request) {
            var path = request.getRequestURI().substring(request.getContextPath().length());
            return request.getQueryString() == null ? path : path + "?" + request.getQueryString();
        }

        /** The path of the Referer when it is a page of this site (same host), otherwise nothing. */
        private static String cameFrom(HttpServletRequest request) {
            var referer = request.getHeader("Referer");
            if (referer == null || referer.length() > 2000) {
                return null;
            }
            try {
                var uri = URI.create(referer);
                if (uri.getHost() == null || !uri.getHost().equalsIgnoreCase(request.getServerName())
                        || uri.getRawPath() == null || !uri.getRawPath().startsWith(request.getContextPath() + "/")) {
                    return null;
                }
                var path = uri.getRawPath().substring(request.getContextPath().length());
                return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }
}
