package com.javaboard.repository.audit;

import com.javaboard.domain.audit.AdminAuditLog;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface AdminAuditLogRepository extends AuditLogRepository<AdminAuditLog> {

    /** One thing an account's actions were about, and when the last of them was. */
    interface TargetLastSeen {

        String getTargetId();

        Instant getLastSeen();
    }

    /** What the account's {@code actions} since {@code since} were about, each once. */
    @Query("select a.targetId as targetId, max(a.createdAt) as lastSeen from AdminAuditLog a "
            + "where a.user.id = :userId and a.action in :actions and a.createdAt >= :since group by a.targetId")
    List<TargetLastSeen> findTargetsLastSeen(@Param("userId") Long userId, @Param("actions") Collection<String> actions,
                                             @Param("since") Instant since);
}
