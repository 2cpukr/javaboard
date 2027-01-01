package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * A member ended the connection with this site at the SNS itself, or left the SNS. Their link goes when they have
 * another way to sign in (a password, another SNS still connected). Otherwise the account and the link stay, marked for
 * administrators, and signing in with the same SNS account again goes on with them ({@link MemberSocialService#recordSignIn}).
 * The link of a member who is not ACTIVE stays too: it keeps a blocked or withdrawn person from signing up anew.
 */
@Service
public class SocialDisconnectService {

    private final UserOAuthAccountRepository links;
    private final MemberLookup members;
    private final AuditRecorder auditRecorder;

    public SocialDisconnectService(UserOAuthAccountRepository links, MemberLookup members, AuditRecorder auditRecorder) {
        this.links = links;
        this.members = members;
        this.auditRecorder = auditRecorder;
    }

    /**
     * Does nothing for an SNS account no member is linked to, one marked before, or a connection that ended ({@code at})
     * before the member last signed in with it or linked it: a notice that came late or twice.
     */
    @Transactional
    public void disconnected(String provider, String providerUserId, Instant at) {
        var owner = links.findUserId(provider, providerUserId);
        if (owner.isEmpty()) {
            return;
        }
        // Two SNSs reporting the same member at once must not each count on the other's link.
        members.hold(owner.get());
        var found = links.findByProviderAndProviderUserId(provider, providerUserId);
        if (found.isEmpty() || found.get().getDisconnectedAt() != null) {
            return;
        }
        var link = found.get();
        if (at.isBefore(link.getConnectedAt()) || link.getLastLoginAt() != null && at.isBefore(link.getLastLoginAt())) {
            return;
        }
        var user = link.getUser();
        boolean kept = user.getStatus() != MemberStatus.ACTIVE || !user.hasPassword()
                && !links.existsByUser_IdAndProviderNotAndDisconnectedAtIsNull(user.getId(), provider);
        if (kept) {
            link.setDisconnectedAt(Instant.now());
        } else {
            links.delete(link);
        }
        auditRecorder.recordSystemAction(AuditAction.MEMBER_SOCIAL_DISCONNECTED, String.valueOf(user.getId()),
                MemberSocialService.detail(provider) + ", linkKept=" + kept);
    }
}
