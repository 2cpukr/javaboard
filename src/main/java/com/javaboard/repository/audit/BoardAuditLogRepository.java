package com.javaboard.repository.audit;

import com.javaboard.domain.audit.BoardAuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface BoardAuditLogRepository extends AuditLogRepository<BoardAuditLog> {

    /** Not a member's row: members' rows start their detail with "username=" (AuditRecorder), kept after a purge. */
    String VISITOR = "(l.detail is null or l.detail not like 'username=%')";

    /** When the member did these actions since {@code since}, newest first (for writing limits). */
    @Query("select l.createdAt from BoardAuditLog l where l.user.id = :userId and l.action in :actions "
            + "and l.createdAt >= :since order by l.createdAt desc")
    List<Instant> findTimesByUser(@Param("userId") Long userId, @Param("actions") Collection<String> actions,
                                  @Param("since") Instant since, Pageable page);

    /** What the account's {@code actions} since {@code since} were about, each once. */
    @Query("select l.targetId as targetId, max(l.createdAt) as lastSeen from BoardAuditLog l "
            + "where l.user.id = :userId and l.action in :actions and l.createdAt >= :since group by l.targetId")
    List<TargetLastSeen> findTargetsLastSeen(@Param("userId") Long userId, @Param("actions") Collection<String> actions,
                                             @Param("since") Instant since);

    /**
     * When visitors from this IP did these actions since {@code since}, newest first. A visitor's row has no member and
     * no "username=" detail (a purged member's rows keep the empty former member).
     */
    @Query("select l.createdAt from BoardAuditLog l where l.user is null and " + VISITOR + " and l.ipAddress = :ip "
            + "and l.action in :actions and l.createdAt >= :since order by l.createdAt desc")
    List<Instant> findTimesByVisitorIp(@Param("ip") String ip, @Param("actions") Collection<String> actions,
                                       @Param("since") Instant since, Pageable page);

    /** {@code [targetType, targetId, row id, IP]}: from where these members did these actions to these targets. */
    @Query("select l.targetType, l.targetId, l.id, l.ipAddress from BoardAuditLog l where l.user.id in :userIds "
            + "and l.action in :actions and l.targetId in :targetIds and l.ipAddress is not null")
    List<Object[]> findAddresses(@Param("userIds") Collection<Long> userIds, @Param("actions") Collection<String> actions,
                                 @Param("targetIds") Collection<String> targetIds);

    /** When any visitor did these actions since {@code since}, newest first. */
    @Query("select l.createdAt from BoardAuditLog l where l.user is null and " + VISITOR + " and l.action in :actions "
            + "and l.createdAt >= :since order by l.createdAt desc")
    List<Instant> findTimesByVisitors(@Param("actions") Collection<String> actions, @Param("since") Instant since,
                                      Pageable page);
}
