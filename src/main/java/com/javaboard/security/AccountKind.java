package com.javaboard.security;

import com.javaboard.domain.audit.AuditAction;
import org.springframework.security.core.Authentication;

/**
 * The two kinds of account and their separate sign-in pages: administrators sign in at {@code /admin/login}, members
 * at {@code /login}. Each page accepts only its own kind; an account of the other kind is refused like a wrong
 * password (see {@link ThrottledAuthenticationProvider}), so the page tells nobody which kind an account is.
 */
public enum AccountKind {

    ADMINISTRATOR("/admin/login", "/admin/logout", AuditAction.ADMIN_LOGIN_SUCCESS),
    MEMBER("/login", "/logout", AuditAction.LOGIN_SUCCESS);

    private final String loginPage;
    private final String logoutUrl;
    private final AuditAction loginAudit;

    AccountKind(String loginPage, String logoutUrl, AuditAction loginAudit) {
        this.loginPage = loginPage;
        this.logoutUrl = logoutUrl;
        this.loginAudit = loginAudit;
    }

    /** The sign-in page, which also takes the form's POST. */
    public String loginPage() {
        return loginPage;
    }

    public String failureUrl() {
        return loginPage + "?error=true";
    }

    /** Where a failure goes that leaves only {@code left} more before sign-ins are refused for {@code minutes}. */
    public String failureUrl(int left, long minutes) {
        return failureUrl() + "&left=" + left + "&minutes=" + minutes;
    }

    /** Where a refused attempt (too many failures) goes. */
    public String lockedUrl() {
        return loginPage + "?error=locked";
    }

    /** Where a refused attempt goes when the lock's remaining time is known. */
    public String lockedUrl(long minutes) {
        return lockedUrl() + "&minutes=" + minutes;
    }

    /** Where a sign-in whose password passed enters its OTP code ({@code OtpSignIn}). */
    public String otpPage() {
        return loginPage + "/otp";
    }

    /** Where a sign-in that must use OTP but has none sets it up first. */
    public String otpSetupPage() {
        return loginPage + "/otp-setup";
    }

    public String logoutUrl() {
        return logoutUrl;
    }

    /** The audit action of a successful sign-in on this kind's page. */
    public AuditAction loginAudit() {
        return loginAudit;
    }

    /** Whether the signed-in account is of this kind (administrators have an {@code admin_users} row). */
    public boolean matches(Authentication authentication) {
        return of(authentication) == this;
    }

    public static AccountKind of(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() != null ? ADMINISTRATOR : MEMBER;
    }
}
