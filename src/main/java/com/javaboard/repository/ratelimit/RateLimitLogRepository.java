package com.javaboard.repository.ratelimit;

import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.domain.ratelimit.RateLimitArea;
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

    /** What a record's requests were sent by and what they asked for, as stored. */
    record Sample(String userAgents, String paths) {
    }

    /** The samples of the address's {@code max} newest records since then (index {@code idx_rate_limit_logs_ip}). */
    @Query("select new com.javaboard.repository.ratelimit.RateLimitLogRepository$Sample(l.userAgents, l.paths) from RateLimitLog l "
            + "where l.ipAddress = :address and l.createdAt >= :since order by l.createdAt desc limit :max")
    List<Sample> samples(@Param("address") String address, @Param("since") Instant since, @Param("max") int max);

    /** How many requests of the address were refused since then. */
    @Query("select coalesce(sum(l.refusedCount), 0) from RateLimitLog l where l.ipAddress = :address and l.createdAt >= :since")
    long refusedOf(@Param("address") String address, @Param("since") Instant since);

    /** The address's records that still hold it off at {@code now}, the longest first. */
    @Query("select l from RateLimitLog l where l.ipAddress = :address and l.createdAt >= :since and l.blockedUntil > :now "
            + "and l.blockedUntil > l.createdAt order by l.blockedUntil desc")
    List<RateLimitLog> holding(@Param("address") String address, @Param("since") Instant since, @Param("now") Instant now);

    /** How many records an address has. */
    record Times(String ipAddress, long times) {
    }

    /** How often each of these addresses went over a limit since then (index {@code idx_rate_limit_logs_ip}). */
    @Query("select new com.javaboard.repository.ratelimit.RateLimitLogRepository$Times(l.ipAddress, count(l)) "
            + "from RateLimitLog l where l.ipAddress in :addresses and l.createdAt >= :since group by l.ipAddress")
    List<Times> countByAddress(@Param("addresses") Collection<String> addresses, @Param("since") Instant since);

    /** How many of these addresses a limit holds off at {@code now}, not counting those that only may not sign in. */
    @Query("select count(distinct l.ipAddress) from RateLimitLog l where l.ipAddress in :addresses and l.createdAt >= :since "
            + "and l.blockedUntil > :now and l.blockedUntil > l.createdAt and l.area <> :signIn")
    long countHeldOff(@Param("addresses") Collection<String> addresses, @Param("since") Instant since, @Param("now") Instant now,
                      @Param("signIn") RateLimitArea signIn);

    /** Adds refused requests to the record, with what sent all of them and what they asked for; its {@code createdAt} names the monthly partition. */
    @Modifying
    @Query("update RateLimitLog l set l.refusedCount = l.refusedCount + :count, l.agentKind = :kind, l.agentName = :name, "
            + "l.userAgents = :userAgents, l.paths = :paths "
            + "where l.id = :id and l.createdAt = :at")
    int addRefused(@Param("id") long id, @Param("at") Instant at, @Param("count") long count,
                   @Param("kind") AgentKind kind, @Param("name") String name, @Param("userAgents") String userAgents,
                   @Param("paths") String paths);
}
