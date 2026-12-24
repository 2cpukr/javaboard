package com.javaboard.service.member.reauth;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.PasswordAttempts;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Confirming who you are once more with your password, typed with the first change to the account (내 정보,
 * {@code ReauthRequiredInterceptor}). Wrong passwords count toward the same limits as signing in
 * ({@link LoginAttemptLimiter}, {@link PasswordAttempts}) and are audited like failed sign-ins, so a stolen session
 * cannot be used to guess the password. Accounts without a password confirm with {@link ReauthService} instead. Not
 * transactional: the failure count must stay when the check fails.
 */
@Service
public class PasswordReauth {

    /** The page the failed attempts are recorded for. */
    public static final String PATH = "/my/profile";

    private final MemberLookup members;
    private final PasswordAttempts passwords;

    public PasswordReauth(MemberLookup members, PasswordAttempts passwords) {
        this.members = members;
        this.passwords = passwords;
    }

    /** 400 for a missing or wrong password, 429 while attempts are refused; returns normally when it matches. */
    public void confirm(Long userId, String password, String ipAddress, String userAgent) {
        var user = members.requireActive(userId);
        if (!user.hasPassword()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, ReauthService.REQUIRED);
        }
        passwords.check(user, password, null, PATH, ipAddress, userAgent);
    }
}
