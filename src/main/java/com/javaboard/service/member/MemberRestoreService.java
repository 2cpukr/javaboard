package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.security.CurrentAdmin;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Brings back a withdrawn member before the purge (사용자 결정 2026-12-21: a member deleted by mistake, or one who
 * withdrew themselves): the withdrawal only changed the status, so the account comes back whole as an active member
 * (username, password, email, nickname, groups, points, SNS links, consents). What was not written while withdrawn
 * (notifications, points) stays unwritten. A purged member cannot come back. The {@link MemberLedger} notes the
 * restore, so a later start-up does not withdraw the member again.
 */
@Service
public class MemberRestoreService {

    public static final String NOT_WITHDRAWN = "완전 삭제 전인 탈퇴 회원만 복구할 수 있습니다.";

    private final MemberLookup members;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;

    public MemberRestoreService(MemberLookup members, CurrentAdmin currentAdmin, AuditRecorder auditRecorder,
                                EntityManager entityManager) {
        this.members = members;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.entityManager = entityManager;
    }

    @Transactional
    public void restore(Long memberId) {
        currentAdmin.require();
        var user = members.require(memberId);
        // Locked like a purge, so the two never both go through.
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        if (user.getStatus() != MemberStatus.WITHDRAWN || user.getPurgedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, NOT_WITHDRAWN);
        }
        user.setStatus(MemberStatus.ACTIVE);
        user.setWithdrawnAt(null);
        auditRecorder.recordAdminAction(AuditAction.MEMBER_RESTORE, String.valueOf(user.getId()));
    }
}
