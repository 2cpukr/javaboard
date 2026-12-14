package com.javaboard.repository.audit;

import com.javaboard.domain.audit.SecurityAuditLog;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface SecurityAuditLogRepository extends AuditLogRepository<SecurityAuditLog> {

    /** Successes and failures since then, in one query: rows of {@code [success, count]}. */
    @Query("select l.success, count(l) from SecurityAuditLog l "
            + "where l.createdAt >= :since group by l.success")
    List<Object[]> countBySuccessSince(@Param("since") Instant since);
}
