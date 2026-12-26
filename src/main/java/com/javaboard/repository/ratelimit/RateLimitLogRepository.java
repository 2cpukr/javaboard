package com.javaboard.repository.ratelimit;

import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.domain.ratelimit.RateLimitLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface RateLimitLogRepository extends JpaRepository<RateLimitLog, Long>, JpaSpecificationExecutor<RateLimitLog> {

    /** How many times clients went over a limit since {@code since} (index {@code idx_rate_limit_logs_created}). */
    long countByCreatedAtGreaterThanEqual(Instant since);

    /** One time an address went over a limit. */
    record Time(String ipAddress, Instant createdAt) {
    }

    /** When these addresses went over any limit from {@code from} to {@code to} (index {@code idx_rate_limit_logs_ip}). */
    @Query("select new com.javaboard.repository.ratelimit.RateLimitLogRepository$Time(l.ipAddress, l.createdAt) from RateLimitLog l "
            + "where l.ipAddress in :addresses and l.createdAt >= :from and l.createdAt <= :to")
    List<Time> times(@Param("addresses") Collection<String> addresses, @Param("from") Instant from, @Param("to") Instant to);

    /** How many times each of these addresses went over a limit since {@code since}, the most first. */
    @Query("select count(l) from RateLimitLog l where l.ipAddress in :addresses and l.createdAt >= :since "
            + "group by l.ipAddress order by count(l) desc")
    List<Long> timesOfEach(@Param("addresses") Collection<String> addresses, @Param("since") Instant since);

    /** Adds refused requests to the record; its {@code createdAt} names the monthly partition. */
    @Modifying
    @Query("update RateLimitLog l set l.refusedCount = l.refusedCount + :count, l.agentKind = :kind, l.agentName = :name "
            + "where l.id = :id and l.createdAt = :at")
    int addRefused(@Param("id") long id, @Param("at") Instant at, @Param("count") long count,
                   @Param("kind") AgentKind kind, @Param("name") String name);
}
