package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.member.AdminMemberAccountView;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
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

    public MemberAccountAdminService(MemberLookup members, UserProfileRepository profiles,
                                     SocialAccountQueryService socialLinks, DisplayTime displayTime,
                                     CurrentAdmin currentAdmin, AuditRecorder auditRecorder) {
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
        return viewOf(user.getId(), user.hasPassword());
    }

    /** Sets the email verified or not; when it already is, nothing changes and nothing is audited. */
    @Transactional
    public AdminMemberAccountView setEmailVerified(Long memberId, boolean verified) {
        currentAdmin.require();
        var user = members.requireChangeable(memberId);
        var profile = profiles.findById(user.getId()).orElseThrow();
        if (Boolean.TRUE.equals(profile.getEmailVerified()) != verified) {
            profile.setEmailVerified(verified);
            profile.setEmailVerifiedAt(verified ? Instant.now() : null);
            if (verified) {
                user.finishEmailWait();
            }
            auditRecorder.recordAdminAction(AuditAction.MEMBER_EMAIL_VERIFIED_SET, String.valueOf(user.getId()),
                    "verified=" + verified);
        }
        return viewOf(user.getId(), user.hasPassword());
    }

    private AdminMemberAccountView viewOf(Long userId, boolean hasPassword) {
        var profile = profiles.findById(userId).orElseThrow();
        var at = profile.getEmailVerifiedAt();
        return new AdminMemberAccountView(Boolean.TRUE.equals(profile.getEmailVerified()),
                at == null ? null : displayTime.formatMinutes(at), hasPassword, socialLinks.links(userId));
    }
}
