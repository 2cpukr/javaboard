package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.dto.member.MemberStatusUpdateRequest;
import com.javaboard.dto.member.MemberView;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * An administrator blocks a member, lifts the block, lets in one kept out by wrong passwords or withdraws the member
 * (soft delete), each audited in the same
 * transaction. Undoing a withdrawal is {@link MemberRestoreService}, purging for good {@link MemberPurgeService}.
 */
@Service
public class MemberStatusAdminService {

    private final MemberLookup members;
    private final MemberSuspensions suspensions;
    private final MemberSignInLocks signInLocks;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final MemberViews views;
    private final ApplicationEventPublisher events;

    public MemberStatusAdminService(MemberLookup members, MemberSuspensions suspensions,
                                    MemberSignInLocks signInLocks, CurrentAdmin currentAdmin,
                                    AuditRecorder auditRecorder, MemberViews views,
                                    ApplicationEventPublisher events) {
        this.events = events;
        this.members = members;
        this.suspensions = suspensions;
        this.signInLocks = signInLocks;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.views = views;
    }

    /**
     * Blocks the member (for a reason, until a day or without end; {@link MemberSuspensions}) or lifts the block.
     * Blocked members cannot sign in. The audit log gets the status and the last blocked day, not the reason.
     */
    @Transactional
    public MemberView updateStatus(Long memberId, MemberStatusUpdateRequest request) {
        currentAdmin.require();
        var user = members.lockChangeable(memberId);
        String detail;
        if (MemberStatus.valueOf(request.status()) == MemberStatus.BLOCKED) {
            suspensions.block(user, request);
            detail = "status=BLOCKED, until=" + (request.noEnd() ? "none" : request.expiresOn());
        } else {
            suspensions.lift(user);
            detail = "status=ACTIVE";
        }

        auditRecorder.recordAdminAction(AuditAction.MEMBER_STATUS_UPDATE, String.valueOf(user.getId()), detail);
        return views.member(user);
    }

    /** Lets the member try signing in again after too many wrong passwords. A blocked member stays blocked. */
    @Transactional
    public void unlockSignIn(Long memberId) {
        currentAdmin.require();
        var user = members.lockChangeable(memberId);
        signInLocks.release(user);
        auditRecorder.recordAdminAction(AuditAction.MEMBER_SIGN_IN_UNLOCK, String.valueOf(user.getId()));
    }

    /**
     * Deletes a member the soft way: the member is marked WITHDRAWN, can no longer sign in and leaves the
     * member list. The row and its data stay, so the username, email and nickname cannot be reused
     * (which also keeps spammers from signing up again with them). Purging is a separate step.
     */
    @Transactional
    public void withdraw(Long memberId) {
        currentAdmin.require();
        var user = members.requireChangeable(memberId);
        user.setStatus(MemberStatus.WITHDRAWN);
        user.setWithdrawnAt(Instant.now());
        suspensions.forget(memberId);

        auditRecorder.recordAdminAction(AuditAction.MEMBER_DELETE, String.valueOf(user.getId()));
        events.publishEvent(new MemberLeavingEvent(memberId));
    }
}
