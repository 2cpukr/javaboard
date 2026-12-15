package com.javaboard.service.member.reauth;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.LockPeriod;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.MemberSelfService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Confirming who you are once more with your password before the member's account pages open (회원 정보 수정,
 * 탈퇴). Wrong passwords count toward the same limits as signing in ({@link LoginAttemptLimiter}) and are audited
 * like failed sign-ins, so a stolen session cannot be used to guess the password. Accounts without a password confirm
 * with {@link ReauthService} instead. Not transactional: the failure count must stay when the check fails.
 */
@Service
public class PasswordReauth {

    public static final String PATH = "/my/reauth/password";

    private final MemberLookup members;
    private final AccountService accounts;
    private final LoginAttemptLimiter limiter;
    private final SecurityFailureAuditor failureAuditor;

    public PasswordReauth(MemberLookup members, AccountService accounts, LoginAttemptLimiter limiter,
                          SecurityFailureAuditor failureAuditor) {
        this.members = members;
        this.accounts = accounts;
        this.limiter = limiter;
        this.failureAuditor = failureAuditor;
    }

    /** 400 for a missing or wrong password, 429 while attempts are refused; returns normally when it matches. */
    public void confirm(Long userId, String password, String ipAddress, String userAgent) {
        var user = members.requireActive(userId);
        if (!user.hasPassword()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, ReauthService.REQUIRED);
        }
        if (password == null || password.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, MemberSelfService.PASSWORD_REQUIRED);
        }
        var locked = limiter.lockRemaining(user.getUsername(), ipAddress);
        if (locked.isPresent()) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, LockPeriod.message(locked.get()));
        }
        if (!accounts.passwordMatches(user, password)) {
            limiter.recordFailure(user.getUsername(), ipAddress);
            failureAuditor.recordLoginFailure(PATH, "BAD_CREDENTIALS", ipAddress, userAgent, userId);
            throw new BusinessException(HttpStatus.BAD_REQUEST, MemberSelfService.WRONG_PASSWORD);
        }
        limiter.recordSuccess(user.getUsername(), ipAddress);
    }
}
