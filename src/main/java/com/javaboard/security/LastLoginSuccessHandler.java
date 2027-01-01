package com.javaboard.security;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.LastLoginService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;

/**
 * After a successful form login, records the last sign-in time and address on the account and an audit log
 * ({@code LOGIN_SUCCESS} on the member page, {@code ADMIN_LOGIN_SUCCESS} on the admin page: who signed in, from where), then hands over to the configured handler
 * (the redirect). A failed write never blocks the sign-in.
 */
public class LastLoginSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(LastLoginSuccessHandler.class);
    /** Request attribute: more about how the sign-in passed (e.g. {@code otp=code}), recorded with it. */
    public static final String DETAIL_ATTRIBUTE = "javaboard.login.DETAIL";

    private final LastLoginService lastLoginService;
    private final AuditRecorder auditRecorder;
    private final AuditAction action;
    private final AuthenticationSuccessHandler delegate;

    public LastLoginSuccessHandler(LastLoginService lastLoginService, AuditRecorder auditRecorder, AuditAction action,
                                   AuthenticationSuccessHandler delegate) {
        this.lastLoginService = lastLoginService;
        this.auditRecorder = auditRecorder;
        this.action = action;
        this.delegate = delegate;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        SignedInWith.remember(request, SignedInWith.USERNAME);
        if (authentication.getPrincipal() instanceof DatabaseUserPrincipal principal) {
            record(lastLoginService, auditRecorder, request, principal, action,
                    request.getAttribute(DETAIL_ATTRIBUTE) instanceof String detail ? detail : null);
        }
        delegate.onAuthenticationSuccess(request, response, authentication);
    }

    /**
     * Records a sign-in: the last login time and address, and the audit log ({@code action}: LOGIN_SUCCESS or
     * ADMIN_LOGIN_SUCCESS for the forms, SOCIAL_LOGIN_SUCCESS for SNS with {@code detail} naming the provider). Failures are logged, never thrown.
     */
    public static void record(LastLoginService lastLoginService, AuditRecorder auditRecorder, HttpServletRequest request,
                              DatabaseUserPrincipal principal, AuditAction action, String detail) {
        try {
            lastLoginService.record(principal.getUserId(), request.getRemoteAddr());
        } catch (RuntimeException e) {
            log.warn("Could not record the last login for user id {}", principal.getUserId(), e);
        }
        try {
            auditRecorder.recordLoginSuccess(action, principal.getUserId(),
                    request.getRemoteAddr(), SecurityFailureAuditor.userAgent(request), detail);
        } catch (RuntimeException e) {
            log.error("Login success audit could not be saved for user id {}", principal.getUserId(), e);
        }
    }
}
