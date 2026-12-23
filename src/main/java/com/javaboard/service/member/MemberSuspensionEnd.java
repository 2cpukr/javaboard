package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.MemberSuspension;
import com.javaboard.domain.member.User;
import com.javaboard.repository.member.MemberSuspensionRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.system.JobLabel;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

/**
 * Lifts the blocks whose last day is over ({@link MemberSuspensions}), every few minutes since a day ends by the
 * service time zone, each member in their own transaction and audited without an administrator. The member's row is
 * locked and the end read again, so a block changed at the same moment (by an administrator or another server) stays.
 */
@Component
public class MemberSuspensionEnd {

    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(MemberSuspensionEnd.class);

    private final MemberSuspensionRepository suspensions;
    private final MemberSuspensions blocks;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;
    private final TransactionTemplate transactions;

    public MemberSuspensionEnd(MemberSuspensionRepository suspensions, MemberSuspensions blocks,
                               AuditRecorder auditRecorder, EntityManager entityManager, TransactionTemplate transactions) {
        this.suspensions = suspensions;
        this.blocks = blocks;
        this.auditRecorder = auditRecorder;
        this.entityManager = entityManager;
        this.transactions = transactions;
    }

    /** Lifts the blocks due now; returns how many. */
    @JobLabel("기간이 끝난 회원 차단 풀기")
    @Scheduled(fixedDelayString = "${javaboard.member.suspension-end-interval:5m}")
    public int liftEnded() {
        var now = Instant.now();
        int lifted = 0;
        long afterId = 0;
        while (true) {
            var due = suspensions.findEnded(now, afterId, PageRequest.of(0, BATCH));
            for (var memberId : due) {
                try {
                    lifted += Boolean.TRUE.equals(transactions.execute(status -> lift(memberId, now))) ? 1 : 0;
                } catch (RuntimeException e) {
                    log.warn("The block of member {} could not be lifted: {}", memberId, e.getClass().getName());
                }
            }
            if (due.size() < BATCH) {
                return lifted;
            }
            afterId = due.getLast();
        }
    }

    private boolean lift(Long memberId, Instant now) {
        var member = entityManager.find(User.class, memberId, LockModeType.PESSIMISTIC_WRITE);
        var suspension = entityManager.find(MemberSuspension.class, memberId);
        if (member == null || suspension == null || !suspension.endedAt(now)) {
            return false;
        }
        if (member.getStatus() != MemberStatus.BLOCKED) {
            blocks.forget(memberId);
            return false;
        }
        blocks.lift(member);
        auditRecorder.recordSystemAction(AuditAction.MEMBER_STATUS_UPDATE, String.valueOf(memberId), "status=ACTIVE, ended=true");
        return true;
    }
}
