package com.javaboard.repository.audit;

import com.javaboard.domain.audit.MemberAuditLog;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

public interface MemberAuditLogRepository extends AuditLogRepository<MemberAuditLog> {

    /** How many times a member did {@code action} since then ({@code idx_member_audit_logs_user}). */
    @Query("select count(l) from MemberAuditLog l where l.user.id = :userId and l.action = :action and l.createdAt >= :since")
    long countActions(Long userId, String action, Instant since);
}
