package com.javaboard.security.social;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.LastLoginSuccessHandler;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.LastLoginService;
import com.javaboard.service.member.MemberSocialService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Records an SNS sign-in like a password one, in a browser and in the member app: when the SNS account was last used,
 * the member's last login and {@code SOCIAL_LOGIN_SUCCESS} in the security log. A failed write never blocks the sign-in.
 */
@Component
public class SocialSignInRecorder {

    private static final Logger log = LoggerFactory.getLogger(SocialSignInRecorder.class);

    private final MemberSocialService memberSocialService;
    private final LastLoginService lastLoginService;
    private final AuditRecorder auditRecorder;

    public SocialSignInRecorder(MemberSocialService memberSocialService, LastLoginService lastLoginService,
                                AuditRecorder auditRecorder) {
        this.memberSocialService = memberSocialService;
        this.lastLoginService = lastLoginService;
        this.auditRecorder = auditRecorder;
    }

    /** @param app whether the member app was signed in, not a browser */
    public void record(HttpServletRequest request, DatabaseUserPrincipal principal, SocialProfile profile, boolean app) {
        try {
            memberSocialService.recordSignIn(profile);
        } catch (RuntimeException e) {
            log.warn("Could not record the SNS sign-in time for user id {}", principal.getUserId(), e);
        }
        LastLoginSuccessHandler.record(lastLoginService, auditRecorder, request, principal,
                AuditAction.SOCIAL_LOGIN_SUCCESS, "provider=" + profile.provider() + (app ? ", client=app" : ""));
    }
}
