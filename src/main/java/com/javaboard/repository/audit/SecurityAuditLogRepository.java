package com.javaboard.repository.audit;

import com.javaboard.domain.audit.SecurityAuditLog;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SecurityAuditLogRepository extends AuditLogRepository<SecurityAuditLog> {

    /** How many rows of an action since then ({@code idx_security_audit_logs_created}). */
    long countByActionAndCreatedAtGreaterThanEqual(String action, Instant since);

    /** Successes and failures since then, in one query: rows of {@code [success, count]}. */
    @Query("select l.success, count(l) from SecurityAuditLog l "
            + "where l.createdAt >= :since group by l.success")
    List<Object[]> countBySuccessSince(@Param("since") Instant since);

    /**
     * The account's sign-ins and failed attempts of {@code actions} since then, newest first, without the rows'
     * other columns ({@code idx_security_audit_logs_user}; the time bound keeps old monthly partitions out).
     */
    @Query("select new com.javaboard.repository.audit.SignInRecord(l.createdAt, l.action, l.path, l.success, "
            + "l.ipAddress, l.userAgent, l.detail) from SecurityAuditLog l "
            + "where l.user.id = :userId and l.createdAt >= :since and l.action in :actions order by l.createdAt desc")
    List<SignInRecord> findSignIns(@Param("userId") Long userId, @Param("since") Instant since,
                                   @Param("actions") List<String> actions, Limit limit);

    /** When the account last did {@code action} since then ({@code idx_security_audit_logs_user}). */
    @Query("select max(l.createdAt) from SecurityAuditLog l "
            + "where l.user.id = :userId and l.createdAt >= :since and l.action = :action")
    Optional<Instant> lastTime(@Param("userId") Long userId, @Param("action") String action,
                               @Param("since") Instant since);

    /** One page of {@link #findSignIns}, for the full list (the caller counts with {@link #countSignIns}). */
    @Query("select new com.javaboard.repository.audit.SignInRecord(l.createdAt, l.action, l.path, l.success, "
            + "l.ipAddress, l.userAgent, l.detail) from SecurityAuditLog l "
            + "where l.user.id = :userId and l.createdAt >= :since and l.action in :actions order by l.createdAt desc")
    List<SignInRecord> findSignInPage(@Param("userId") Long userId, @Param("since") Instant since,
                                      @Param("actions") List<String> actions, Pageable pageable);

    @Query("select count(l) from SecurityAuditLog l "
            + "where l.user.id = :userId and l.createdAt >= :since and l.action in :actions")
    long countSignIns(@Param("userId") Long userId, @Param("since") Instant since,
                      @Param("actions") List<String> actions);
}
