package com.javaboard.repository.attacklog;

import com.javaboard.domain.attacklog.AttackKind;
import com.javaboard.domain.attacklog.AttackLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface AttackLogRepository extends JpaRepository<AttackLog, Long> {

    /** Adds {@code hits} to the address's row of the day and kind, with the latest request, browser and time. */
    @Modifying
    @Query("""
            update AttackLog a set a.hitCount = a.hitCount + :hits, a.lastRequest = :request, a.userAgent = :userAgent,
                   a.lastSeenAt = :lastSeen
            where a.ipAddress = :ip and a.seenOn = :day and a.kind = :kind""")
    int addHits(@Param("ip") String ipAddress, @Param("day") LocalDate seenOn, @Param("kind") AttackKind kind,
                @Param("hits") long hits, @Param("request") String lastRequest, @Param("userAgent") String userAgent,
                @Param("lastSeen") Instant lastSeenAt);

    /** The address's rows since the day (index of the unique key). */
    List<AttackLog> findByIpAddressAndSeenOnGreaterThanEqual(String ipAddress, LocalDate from);

    /** One page of the client addresses in the days, each with its days added up, the latest first; only {@code ip} unless it is null. */
    @Query(value = """
            select new com.javaboard.repository.attacklog.AttackTotal(max(a.id), a.ipAddress, sum(a.hitCount),
                   min(a.firstSeenAt), max(a.lastSeenAt))
            from AttackLog a
            where a.seenOn between :from and :to and (cast(:ip as string) is null or a.ipAddress = :ip)
            group by a.ipAddress order by max(a.lastSeenAt) desc, a.ipAddress""",
            countQuery = """
            select count(distinct a.ipAddress) from AttackLog a
            where a.seenOn between :from and :to and (cast(:ip as string) is null or a.ipAddress = :ip)""")
    Page<AttackTotal> findTotals(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("ip") String ipAddress,
                                 Pageable page);

    /** What each of the addresses tried in the days, a row a kind, most first. */
    @Query("""
            select new com.javaboard.repository.attacklog.AttackKindTotal(max(a.id), a.ipAddress, sum(a.hitCount))
            from AttackLog a where a.seenOn between :from and :to and a.ipAddress in :addresses
            group by a.ipAddress, a.kind order by sum(a.hitCount) desc, max(a.id) desc""")
    List<AttackKindTotal> findKinds(@Param("addresses") Collection<String> addresses, @Param("from") LocalDate from,
                                    @Param("to") LocalDate to);
}
