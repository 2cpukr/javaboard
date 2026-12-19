package com.javaboard.service.member;

import com.javaboard.domain.member.User;
import com.javaboard.dto.member.SocialLinkCandidate;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.LockPeriod;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.security.social.SocialProviders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Linking an SNS sign-in to the existing account with the same email: the account's password proves it is the same
 * person, so an email alone never hands over an account. Password tries count toward the same limits as form login
 * ({@link LoginAttemptLimiter}) and failures are audited like failed sign-ins. Not transactional itself: the failure
 * count must stay when the check fails; the link is made by {@link MemberSocialService#link}.
 */
@Service
public class SocialLinkConfirmService {

    public static final String PATH = "/login/social/link";
    public static final String ADMIN_REFUSED = "관리자 계정에는 SNS를 연동할 수 없습니다.";
    public static final String NO_PASSWORD = "이 계정은 비밀번호가 없습니다. 연동된 SNS로 로그인한 뒤 마이페이지에서 연동하세요.";

    private final UserRepository userRepository;
    private final AdminUserRepository adminUserRepository;
    private final AccountService accountService;
    private final LoginAttemptLimiter limiter;
    private final SecurityFailureAuditor failureAuditor;
    private final MemberSocialService memberSocialService;
    private final SocialProviders providers;

    public SocialLinkConfirmService(UserRepository userRepository, AdminUserRepository adminUserRepository,
                                    AccountService accountService, LoginAttemptLimiter limiter,
                                    SecurityFailureAuditor failureAuditor, MemberSocialService memberSocialService,
                                    SocialProviders providers) {
        this.userRepository = userRepository;
        this.adminUserRepository = adminUserRepository;
        this.accountService = accountService;
        this.limiter = limiter;
        this.failureAuditor = failureAuditor;
        this.memberSocialService = memberSocialService;
        this.providers = providers;
    }

    /** The account with the SNS account's email, or empty when there is none (any more). */
    public Optional<SocialLinkCandidate> candidate(SocialProfile profile) {
        return account(profile).map(user -> new SocialLinkCandidate(mask(user.getUsername()),
                providers.label(profile.provider()), user.hasPassword(), isAdmin(user)));
    }

    /**
     * Checks the account's password and links the SNS account to it; returns the account's id to sign in as.
     * 400 with field {@code password} for a wrong password, 429 while sign-in attempts are refused.
     */
    public Long confirm(SocialProfile profile, String password, String ipAddress, String userAgent) {
        var user = account(profile).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "연동할 계정을 찾을 수 없습니다."));
        if (isAdmin(user)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, ADMIN_REFUSED);
        }
        if (!user.hasPassword()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NO_PASSWORD);
        }
        var locked = limiter.lockRemaining(user.getUsername(), ipAddress);
        if (locked.isPresent()) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "password", LockPeriod.message(locked.get()));
        }
        if (!accountService.passwordMatches(user, password)) {
            limiter.recordFailure(user.getUsername(), ipAddress);
            failureAuditor.recordLoginFailure(PATH, "BAD_CREDENTIALS", ipAddress, userAgent, user.getId());
            throw new BusinessException(HttpStatus.BAD_REQUEST, "password", MemberSelfService.WRONG_PASSWORD);
        }
        limiter.recordSuccess(user.getUsername(), ipAddress);
        memberSocialService.link(user.getId(), profile);
        return user.getId();
    }

    private Optional<User> account(SocialProfile profile) {
        var resolution = memberSocialService.resolve(profile);
        if (resolution.outcome() != MemberSocialService.Outcome.EMAIL_IN_USE) {
            return Optional.empty();
        }
        return userRepository.findById(resolution.userId());
    }

    private boolean isAdmin(User user) {
        // An administrator that is also a member links SNS for its member side (SNS never signs in to the admin area).
        return adminUserRepository.findByUser_Id(user.getId()).map(admin -> !admin.memberSide()).orElse(false);
    }

    /** Shows the first few characters only: enough to recognize one's own account, not to learn someone else's. */
    static String mask(String username) {
        int shown = Math.min(3, Math.max(1, username.length() / 3));
        return username.substring(0, shown) + "*".repeat(username.length() - shown);
    }
}
