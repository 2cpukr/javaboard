package com.javaboard.service.member.recovery;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.EmailVerification;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.EmailTokens;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Sets a new password through a mailed reset link ({@link AccountRecoveryService}). The link works while it is unused
 * and unexpired, the account is still a recoverable member and its email is still the one the link went to and still
 * verified. A reset ends the account's other sessions (as any password change does), lifts the refusal of sign-ins
 * after wrong passwords (which is often what brought the member here) and is recorded as {@code MEMBER_PASSWORD_RESET}.
 */
@Service
public class PasswordResetService {

    public static final String LINK_INVALID = "링크가 만료되었거나 이미 사용되었습니다. 비밀번호 찾기를 다시 하세요.";

    private final EmailTokens tokens;
    private final UserProfileRepository profileRepository;
    private final AccountRecoveryService recovery;
    private final AccountService accountService;
    private final LoginAttemptLimiter signInLimits;
    private final AuditRecorder auditRecorder;

    public PasswordResetService(EmailTokens tokens,
                                UserProfileRepository profileRepository, AccountRecoveryService recovery,
                                AccountService accountService, LoginAttemptLimiter signInLimits,
                                AuditRecorder auditRecorder) {
        this.tokens = tokens;
        this.profileRepository = profileRepository;
        this.recovery = recovery;
        this.accountService = accountService;
        this.signInLimits = signInLimits;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public boolean valid(String token) {
        return usable(token).isPresent();
    }

    /** Sets the new password; 400 {@link #LINK_INVALID} when the link no longer works. */
    @Transactional
    public void reset(String token, String newPassword) {
        var row = usable(token).filter(tokens::use)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, LINK_INVALID));
        var user = row.getUser();
        accountService.changePassword(user, newPassword);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_PASSWORD_RESET, user);
        signInLimits.forget(user.getUsername());
    }

    private Optional<EmailVerification> usable(String token) {
        return tokens.usable(token, AccountRecoveryService.PASSWORD_RESET)
                .filter(row -> recovery.recoverable(row.getUser()))
                .filter(row -> profileRepository.findById(row.getUser().getId())
                        .map(profile -> AccountRecoveryService.recoversWith(profile, row.getEmail())).orElse(false));
    }
}
