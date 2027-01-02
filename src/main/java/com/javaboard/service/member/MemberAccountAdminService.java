package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.dto.member.AdminMemberAccountView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.recovery.AccountRecoveryService;
import com.javaboard.service.member.connect.SocialConnectMails;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * The account part of the admin member edit dialog: whether the member's email is verified (administrators may set
 * it either way, audited as MEMBER_EMAIL_VERIFIED_SET) and their SNS links (unlinked through
 * {@link MemberSocialService#unlinkByAdmin}). Members are not notified.
 */
@Service
public class MemberAccountAdminService {

    private final MemberLookup members;
    private final UserProfileRepository profiles;
    private final SocialAccountQueryService socialLinks;
    private final DisplayTime displayTime;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final AccountRecoveryService recovery;
    private final SocialConnectMails socialMails;

    public MemberAccountAdminService(MemberLookup members, UserProfileRepository profiles,
                                     SocialAccountQueryService socialLinks, DisplayTime displayTime,
                                     CurrentAdmin currentAdmin, AuditRecorder auditRecorder,
                                     AccountRecoveryService recovery, SocialConnectMails socialMails) {
        this.socialMails = socialMails;
        this.recovery = recovery;
        this.members = members;
        this.profiles = profiles;
        this.socialLinks = socialLinks;
        this.displayTime = displayTime;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public AdminMemberAccountView view(Long memberId) {
        var user = members.requireChangeable(memberId);
        return viewOf(user);
    }

    /** Sets the email verified or not; when it already is, nothing changes and nothing is audited. */
    @Transactional
    public AdminMemberAccountView setEmailVerified(Long memberId, boolean verified) {
        currentAdmin.require();
        var user = members.requireChangeable(memberId);
        var profile = profiles.findById(user.getId()).orElse(null);
        if (profile == null || profile.getEmail() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이메일이 없는 회원입니다. 이메일을 먼저 넣어 주세요.");
        }
        if (Boolean.TRUE.equals(profile.getEmailVerified()) != verified) {
            profile.setEmailVerified(verified);
            profile.setEmailVerifiedAt(verified ? Instant.now() : null);
            if (verified) {
                user.finishEmailWait();
            }
            auditRecorder.recordAdminAction(AuditAction.MEMBER_EMAIL_VERIFIED_SET, String.valueOf(user.getId()),
                    "verified=" + verified);
        }
        return viewOf(user);
    }

    private AdminMemberAccountView viewOf(User user) {
        var userId = user.getId();
        var profile = profiles.findById(userId);
        var at = profile.map(UserProfile::getEmailVerifiedAt).orElse(null);
        return new AdminMemberAccountView(profile.map(UserProfile::getEmailVerified).orElse(false),
                at == null ? null : displayTime.formatMinutes(at), user.hasPassword(),
                profile.map(found -> recovery.canReset(user, found)).orElse(false), socialLinks.links(userId),
                socialLinks.disconnected(userId), socialMails.view(user));
    }
}
