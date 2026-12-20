package com.javaboard.security.github;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.security.otp.OtpPolicy;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An administrator's GitHub account as the second sign-in step instead of OTP (user decision 2026-12-20): link it
 * (only one with GitHub's own two-factor sign-in on, and one GitHub account for one administrator), check it at sign-in
 * and unlink it. Linking replaces OTP and setting OTP up replaces the link. Linking and unlinking are audited in the
 * same transaction, without the account's name.
 */
@Service
public class GithubSecondFactor {

    public static final String NO_TWO_FACTOR = "GitHub 계정에 2단계 인증(two-factor authentication)을 켠 뒤 다시 하세요.";
    public static final String TAKEN = "다른 관리자가 이미 연결한 GitHub 계정입니다.";
    public static final String OTHER_ACCOUNT = "연결한 GitHub 계정이 아닙니다.";
    public static final String FAILED = "GitHub에서 확인하지 못했습니다. 다시 시도하세요.";
    public static final String REQUIRED = "관리자 2단계 인증 필수 설정이 켜져 있어 해제할 수 없습니다. OTP로 바꾸는 것은 됩니다.";

    private final UserRepository users;
    private final CurrentAdmin currentAdmin;
    private final OtpPolicy policy;
    private final AuditRecorder auditRecorder;

    public GithubSecondFactor(UserRepository users, CurrentAdmin currentAdmin, OtpPolicy policy, AuditRecorder auditRecorder) {
        this.users = users;
        this.currentAdmin = currentAdmin;
        this.policy = policy;
        this.auditRecorder = auditRecorder;
    }

    /** Whether the account signs in with GitHub. */
    @Transactional(readOnly = true)
    public boolean linked(long userId) {
        return users.findById(userId).map(user -> user.githubLinked()).orElse(false);
    }

    /** The linked account's name, for the screens; null when none. */
    @Transactional(readOnly = true)
    public String linkedLogin(long userId) {
        return users.findById(userId).filter(user -> user.githubLinked()).map(user -> user.getGithubLogin()).orElse(null);
    }

    /** Whether {@code account} is the one linked to {@code userId}, with GitHub's two-factor sign-in still on. */
    @Transactional(readOnly = true)
    public boolean matches(long userId, GithubAccounts.Account account) {
        return account.twoFactor() && users.findById(userId)
                .map(user -> user.getGithubId() != null && user.getGithubId() == account.id()).orElse(false);
    }

    /** Why {@code account} cannot be linked to {@code userId}; null when it can. */
    @Transactional(readOnly = true)
    public String refusal(long userId, GithubAccounts.Account account) {
        if (!account.twoFactor()) {
            return NO_TWO_FACTOR;
        }
        return users.findByGithubId(account.id()).filter(user -> !user.getId().equals(userId)).isPresent() ? TAKEN : null;
    }

    /** Links {@code account} to the signed-in administrator, replacing OTP or another account. */
    @Transactional
    public void link(GithubAccounts.Account account) {
        var admin = currentAdmin.require();
        var refused = refusal(admin.getUser().getId(), account);
        if (refused != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, refused);
        }
        users.findForOtp(admin.getUser().getId()).orElseThrow().linkGithub(account.id(), account.login());
        auditRecorder.recordAdminAction(AuditAction.ADMIN_GITHUB_LINK, String.valueOf(admin.getId()));
    }

    /** Unlinks the signed-in administrator's account (refused while a second step is required). */
    @Transactional
    public void unlink() {
        var admin = currentAdmin.require();
        if (policy.requiredFor(admin)) {
            throw new BusinessException(HttpStatus.CONFLICT, REQUIRED);
        }
        users.findForOtp(admin.getUser().getId()).orElseThrow().unlinkGithub();
        auditRecorder.recordAdminAction(AuditAction.ADMIN_GITHUB_UNLINK, String.valueOf(admin.getId()));
    }
}
