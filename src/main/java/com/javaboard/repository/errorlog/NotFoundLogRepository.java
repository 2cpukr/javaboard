package com.javaboard.repository.errorlog;

import com.javaboard.domain.errorlog.NotFoundLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface NotFoundLogRepository extends JpaRepository<NotFoundLog, Long> {

    /** Adds {@code hits} to the address's row of the day, with the latest path, browser and time. */
    @Modifying
    @Query("""
            update NotFoundLog n set n.hitCount = n.hitCount + :hits, n.lastPath = :path, n.userAgent = :userAgent,
                   n.lastSeenAt = :lastSeen
            where n.ipAddress = :ip and n.seenOn = :day and n.status = :status and n.adminArea = :adminArea""")
    int addHits(@Param("ip") String ipAddress, @Param("day") LocalDate seenOn, @Param("status") int status,
                @Param("adminArea") boolean adminArea, @Param("hits") long hits, @Param("path") String lastPath,
                @Param("userAgent") String userAgent, @Param("lastSeen") Instant lastSeenAt);

    /** The address's rows since the day (index of the unique key). */
    List<NotFoundLog> findByIpAddressAndSeenOnGreaterThanEqual(String ipAddress, LocalDate from);

    /** One page of the client addresses with such requests in the days, each with its days added up, most first;
     *  only {@code ip} unless it is null. */
    @Query(value = """
            select new com.javaboard.repository.errorlog.NotFoundTotal(max(n.id), n.ipAddress, sum(n.hitCount),
                   min(n.firstSeenAt), max(n.lastSeenAt))
            from NotFoundLog n
            where n.status = :status and n.adminArea = :adminArea and n.seenOn between :from and :to
              and (cast(:ip as string) is null or n.ipAddress = :ip)
            group by n.ipAddress order by sum(n.hitCount) desc, max(n.lastSeenAt) desc, n.ipAddress""",
            countQuery = """
            select count(distinct n.ipAddress) from NotFoundLog n
            where n.status = :status and n.adminArea = :adminArea and n.seenOn between :from and :to
              and (cast(:ip as string) is null or n.ipAddress = :ip)""")
    Page<NotFoundTotal> findTotals(@Param("status") int status, @Param("adminArea") boolean adminArea,
                                   @Param("from") LocalDate from, @Param("to") LocalDate to, @Param("ip") String ipAddress,
                                   Pageable page);
}
