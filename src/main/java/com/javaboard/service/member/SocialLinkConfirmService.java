package com.javaboard.service.member;

import com.javaboard.domain.common.Masked;
import com.javaboard.domain.member.User;
import com.javaboard.dto.member.SocialLinkCandidate;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.AdminAccounts;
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

    /** Where the password is asked, as the security log keeps a wrong one: the web's page and the app's request. */
    public static final String PATH = "/login/social/link";
    public static final String APP_PATH = "/api/v1/auth/social/link";
    public static final String ADMIN_REFUSED = "관리자 계정에는 SNS를 연동할 수 없습니다.";
    public static final String NO_PASSWORD = "이 계정은 비밀번호가 없습니다. 연동된 SNS로 로그인한 뒤 내 정보에서 연동하세요.";

    private final UserRepository userRepository;
    private final AdminAccounts adminAccounts;
    private final PasswordAttempts passwordAttempts;
    private final MemberSocialService memberSocialService;
    private final SocialProviders providers;

    public SocialLinkConfirmService(UserRepository userRepository, AdminAccounts adminAccounts,
                                    PasswordAttempts passwordAttempts, MemberSocialService memberSocialService,
                                    SocialProviders providers) {
        this.userRepository = userRepository;
        this.adminAccounts = adminAccounts;
        this.passwordAttempts = passwordAttempts;
        this.memberSocialService = memberSocialService;
        this.providers = providers;
    }

    /** The account with the SNS account's email, or empty when there is none (any more). */
    public Optional<SocialLinkCandidate> candidate(SocialProfile profile) {
        if (!profile.emailVerified()) {
            // Anyone may write any address into some SNS accounts: tell nothing about the account that has it.
            return account(profile).map(user -> new SocialLinkCandidate(null, providers.label(profile.provider()), true, false));
        }
        return account(profile).map(user -> new SocialLinkCandidate(Masked.text(user.getUsername()),
                providers.label(profile.provider()), user.hasPassword(), isAdmin(user)));
    }

    /**
     * Checks the account's password and links the SNS account to it; returns the account's id to sign in as.
     * 400 with field {@code password} for a wrong password, 429 while sign-in attempts are refused.
     *
     * @param path where it was asked ({@link #PATH} or {@link #APP_PATH})
     */
    public Long confirm(SocialProfile profile, String password, String path, String ipAddress, String userAgent) {
        var user = account(profile).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "연동할 계정을 찾을 수 없습니다."));
        if (profile.emailVerified() && isAdmin(user)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, ADMIN_REFUSED);
        }
        if (!user.hasPassword()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NO_PASSWORD);
        }
        passwordAttempts.check(user, password, "password", path, ipAddress, userAgent);
        if (isAdmin(user)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, ADMIN_REFUSED);
        }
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
        return adminAccounts.of(user.getId()).map(admin -> !admin.memberSide()).orElse(false);
    }

}
