package com.javaboard.service.member;

import com.javaboard.domain.member.User;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.LockPeriod;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.otp.OtpPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Checks a password a signed-in member types again (본인 확인, 비밀번호 변경·탈퇴, SNS 연동) under the same limits as
 * signing in ({@link LoginAttemptLimiter}): 429 while attempts are refused, and a wrong password counts as a failed
 * sign-in and is audited like one, so a stolen session cannot be used to guess the password. Errors go to
 * {@code field} ({@code null} for the request as a whole).
 */
@Component
public class PasswordAttempts {

    private final AccountService accounts;
    private final LoginAttemptLimiter limiter;
    private final SecurityFailureAuditor failureAuditor;
    private final OtpPolicy otpPolicy;

    public PasswordAttempts(AccountService accounts, LoginAttemptLimiter limiter, SecurityFailureAuditor failureAuditor,
                            OtpPolicy otpPolicy) {
        this.accounts = accounts;
        this.limiter = limiter;
        this.failureAuditor = failureAuditor;
        this.otpPolicy = otpPolicy;
    }

    /** Returns normally when {@code password} is the account's; {@code path} names the page in the security log. */
    public void check(User user, String password, String field, String path, String ipAddress, String userAgent) {
        if (password == null || password.isEmpty()) {
            throw error(HttpStatus.BAD_REQUEST, field, MemberSelfService.PASSWORD_REQUIRED);
        }
        var locked = limiter.lockRemaining(user.getUsername(), ipAddress);
        if (locked.isPresent()) {
            throw error(HttpStatus.TOO_MANY_REQUESTS, field, LockPeriod.message(locked.get()));
        }
        if (!accounts.passwordMatches(user, password)) {
            limiter.recordFailure(user.getUsername(), ipAddress);
            failureAuditor.recordLoginFailure(path, "BAD_CREDENTIALS", ipAddress, userAgent, user.getId());
            throw error(HttpStatus.BAD_REQUEST, field, MemberSelfService.WRONG_PASSWORD);
        }
        // An administrator's failures are cleared by the second step only, not by the password typed as a member.
        if (!otpPolicy.guards(user)) {
            limiter.recordSuccess(user.getUsername(), ipAddress);
        }
    }

    private static BusinessException error(HttpStatus status, String field, String message) {
        return field == null ? new BusinessException(status, message) : new BusinessException(status, field, message);
    }
}
