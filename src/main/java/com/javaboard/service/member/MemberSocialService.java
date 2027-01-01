package com.javaboard.service.member;

import com.javaboard.domain.common.Masked;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.dto.member.SocialSignupForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.social.SocialProfile;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.restriction.SiteRestrictions;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * SNS sign-up and links ({@code user_oauth_accounts}): what a provider's answer leads to, signing up with it, and
 * linking or unlinking a member's SNS accounts. One SNS account belongs to one member, and a member links at most one
 * account per provider. Administrators never sign in or link through SNS. Changes are audited in the same transaction
 * with the provider in the detail.
 */
@Service
public class MemberSocialService {

    public static final String IDENTITY_TAKEN = "이미 다른 계정에 연동된 SNS 계정입니다.";
    public static final String PROVIDER_LINKED = "이미 연동된 SNS입니다. 연동을 해제한 뒤 다시 연동하세요.";
    public static final String NOT_LINKED = "연동되지 않은 SNS입니다.";
    public static final String LAST_SIGN_IN_METHOD =
            "로그인할 방법이 없어지므로 해제할 수 없습니다. 비밀번호를 설정하거나 다른 SNS를 연동한 뒤 해제하세요.";

    /** What a provider's answer leads to. */
    public enum Outcome {
        /** The SNS account is linked: sign in as {@code userId}. */
        LINKED,
        /** Not linked, but an account uses the same email ({@code userId}): link after its password. */
        EMAIL_IN_USE,
        /** Nobody: sign up. */
        NEW
    }

    public record Resolution(Outcome outcome, Long userId) {
    }

    public record LinkedMember(Long userId, String nickname, Instant joinedAt) {
    }

    private final AccountService accountService;
    private final MemberLookup members;
    private final UserOAuthAccountRepository links;
    private final UserProfileRepository profileRepository;
    private final ApplicationEventPublisher events;
    private final AuditRecorder auditRecorder;
    private final MemberAccountRules rules;
    private final MemberConsentService consents;
    private final SiteRestrictions restrictions;

    public MemberSocialService(AccountService accountService, MemberLookup members, UserOAuthAccountRepository links,
                               UserProfileRepository profileRepository, ApplicationEventPublisher events,
                               AuditRecorder auditRecorder, MemberAccountRules rules, MemberConsentService consents,
                               SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.accountService = accountService;
        this.members = members;
        this.links = links;
        this.profileRepository = profileRepository;
        this.events = events;
        this.auditRecorder = auditRecorder;
        this.rules = rules;
        this.consents = consents;
    }

    @Transactional(readOnly = true)
    public Resolution resolve(SocialProfile profile) {
        var linked = links.findByProviderAndProviderUserId(profile.provider(), profile.providerUserId());
        if (linked.isPresent()) {
            return new Resolution(Outcome.LINKED, linked.get().getUser().getId());
        }
        var email = new SocialSignupForm(null, profile.email()).getEmail();
        if (email != null) {
            var sameEmail = profileRepository.findByEmail(email);
            if (sameEmail.isPresent()) {
                return new Resolution(Outcome.EMAIL_IN_USE, sameEmail.get().getUserId());
            }
        }
        return new Resolution(Outcome.NEW, null);
    }

    /** The member the SNS account is linked to, or empty when it is nobody's (any more). */
    @Transactional(readOnly = true)
    public Optional<LinkedMember> linkedMember(SocialProfile profile) {
        return links.findByProviderAndProviderUserId(profile.provider(), profile.providerUserId()).map(link -> {
            var user = link.getUser();
            var nickname = profileRepository.findById(user.getId()).orElseThrow().getNickname();
            return new LinkedMember(user.getId(), nickname, user.getCreatedAt());
        });
    }

    /**
     * The sign-up form filled with what the provider shared, leaving out an email or nickname already in use, an email
     * of a blocked domain and a nickname that may not be used; spaces side by side in it become one.
     */
    @Transactional(readOnly = true)
    public SocialSignupForm suggestedForm(SocialProfile profile) {
        var form = new SocialSignupForm(profile.nickname(), profile.email());
        if (form.getEmail() != null && (profileRepository.existsByEmail(form.getEmail()) || !rules.allowsOwnEmail(form.getEmail()))) {
            form.setEmail(null);
        }
        if (form.getNickname() != null) {
            form.setNickname(form.getNickname().replaceAll(" {2,}", " "));
        }
        if (form.getNickname() != null && (profileRepository.existsByNickname(form.getNickname())
                || !rules.allowsNickname(form.getNickname()))) {
            form.setNickname(null);
        }
        return form;
    }

    /**
     * Creates an ACTIVE member without a password and with a generated username, records the agreements of the form,
     * joins the sign-up group and links the SNS account. 409 with the field when the email or nickname is taken. The
     * email is saved as verified when it is the one the provider vouched for ({@link SocialProfile#emailVerified()}),
     * so the member gets no verification mail and can recover the account by it.
     */
    @Transactional
    public User register(SocialProfile profile, SocialSignupForm form) {
        restrictions.requireSignupOpen();
        requireUnlinked(profile);
        rules.requireAllowedNickname(form.getNickname());
        rules.requireOwnEmail(form.getEmail());
        var account = accountService.createWithGeneratedUsername(profile.provider(), form.getNickname(), form.getEmail());
        var user = account.user();
        if (vouchedFor(profile, form.getEmail())) {
            account.profile().setEmailVerified(true);
            account.profile().setEmailVerifiedAt(Instant.now());
        }
        consents.recordSignup(user, form);
        addLink(user, profile);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_SOCIAL_REGISTER, user, detail(profile.provider()));
        events.publishEvent(new MemberRegisteredEvent(user.getId()));
        return user;
    }

    /** Links the SNS account to an ACTIVE member (not an administrator, 404). */
    @Transactional
    public void link(Long userId, SocialProfile profile) {
        var user = members.requireActive(userId);
        requireUnlinked(profile);
        if (links.findByUser_IdAndProvider(userId, profile.provider()).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, PROVIDER_LINKED);
        }
        addLink(user, profile);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_SOCIAL_LINK, user, detail(profile.provider()));
    }

    /** Unlinks a provider, unless it is the member's only way to sign in (no password, no other link). */
    @Transactional
    public void unlink(Long userId, String provider) {
        var user = members.requireActive(userId);
        var link = requireLink(user, provider);
        if (!user.hasPassword() && !links.existsByUser_IdAndProviderNotAndDisconnectedAtIsNull(userId, provider)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, LAST_SIGN_IN_METHOD);
        }
        links.delete(link);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_SOCIAL_UNLINK, user, detail(provider));
    }

    /**
     * An administrator unlinking a member's provider (admin member dialog), also their only way to sign in: the
     * administrator has a reason, and was told so before. 404 for no such member (or an administrator), 409 once
     * withdrawn.
     */
    @Transactional
    public void unlinkByAdmin(Long memberId, String provider) {
        var user = members.requireChangeable(memberId);
        links.delete(requireLink(user, provider));
        auditRecorder.recordAdminAction(AuditAction.MEMBER_SOCIAL_ADMIN_UNLINK, String.valueOf(user.getId()),
                detail(provider));
    }

<<<<<<< HEAD
    /**
     * The SNS account takes the place of every one the member has linked (연결 메일, {@code SocialConnectService}): they lost
     * those. 409 {@link #IDENTITY_TAKEN} when it is another member's.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void replaceLinks(User user, SocialProfile profile) {
        if (links.findUserId(profile.provider(), profile.providerUserId()).filter(owner -> !owner.equals(user.getId())).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, IDENTITY_TAKEN);
        }
        links.deleteAll(links.findAllByUser_IdOrderByConnectedAtAsc(user.getId()));
        links.flush();
        addLink(user, profile);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_SOCIAL_CONNECT, user, detail(profile.provider()));
    }

    private void removeLink(User user, String provider) {
        var link = links.findByUser_IdAndProvider(user.getId(), provider)
=======
    private UserOAuthAccount requireLink(User user, String provider) {
        return links.findByUser_IdAndProvider(user.getId(), provider)
>>>>>>> 41f5011b0be8dc832bb6bfec02cac837378cbd81
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_LINKED));
    }

    /** Remembers when the SNS account was last used to sign in; it is connected again if it was ended at the SNS. */
    @Transactional
    public void recordSignIn(SocialProfile profile) {
        links.findByProviderAndProviderUserId(profile.provider(), profile.providerUserId())
                .ifPresent(link -> {
                    link.setLastLoginAt(Instant.now());
                    link.setDisconnectedAt(null);
                    link.setProviderEmail(Masked.email(profile.email()));
                    if (profile.revokeToken() != null) {
                        link.setRevokeToken(profile.revokeToken());
                    }
                });
    }

    private void addLink(User user, SocialProfile profile) {
        var link = new UserOAuthAccount(user, profile.provider(), profile.providerUserId(), Masked.email(profile.email()));
        link.setRevokeToken(profile.revokeToken());
        links.save(link);
    }

    private void requireUnlinked(SocialProfile profile) {
        if (links.findByProviderAndProviderUserId(profile.provider(), profile.providerUserId()).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, IDENTITY_TAKEN);
        }
    }

    /** The provider checked this very email (not one the member typed instead on the sign-up form). */
    static boolean vouchedFor(SocialProfile profile, String email) {
        return profile.emailVerified() && email != null
                && email.equals(new SocialSignupForm(null, profile.email()).getEmail());
    }

    static String detail(String provider) {
        return "provider=" + provider;
    }
}
