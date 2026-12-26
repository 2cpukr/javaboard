package com.javaboard.repository.analytics;

import com.javaboard.domain.analytics.UserAgentIpStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface UserAgentIpStatRepository extends JpaRepository<UserAgentIpStat, Long> {

    /** Adds to an address's day; 0 when it has no row yet. */
    @Modifying
    @Query("update UserAgentIpStat s set s.requestCount = s.requestCount + :requests, s.blockedCount = s.blockedCount + :blocked, "
            + "s.lastSeenAt = :lastSeen where s.agentHash = :hash and s.statDate = :day and s.ipAddress = :ip")
    int addCounts(@Param("hash") String hash, @Param("day") LocalDate day, @Param("ip") String ipAddress,
                  @Param("requests") long requests, @Param("blocked") long blocked, @Param("lastSeen") Instant lastSeen);

    /** One address's days added up; {@code id} is one of its rows, which stands for the address in links. */
    record Address(Long id, String ipAddress, long requests, long blocked, Instant last) {
    }

    /** The addresses a User-Agent came from since the day, most requests first. */
    @Query("select new com.javaboard.repository.analytics.UserAgentIpStatRepository$Address(max(s.id), s.ipAddress, "
            + "sum(s.requestCount), sum(s.blockedCount), max(s.lastSeenAt)) from UserAgentIpStat s "
            + "where s.agentHash = :hash and s.statDate >= :from group by s.ipAddress "
            + "order by sum(s.requestCount) desc, s.ipAddress limit :max")
    List<Address> addresses(@Param("hash") String hash, @Param("from") LocalDate from, @Param("max") int max);

    /** Every address's days added up. */
    record Total(long addresses, long requests, long blocked) {
    }

    @Query("select new com.javaboard.repository.analytics.UserAgentIpStatRepository$Total(count(distinct s.ipAddress), "
            + "coalesce(sum(s.requestCount), 0), coalesce(sum(s.blockedCount), 0)) from UserAgentIpStat s "
            + "where s.agentHash = :hash and s.statDate >= :from")
    Total total(@Param("hash") String hash, @Param("from") LocalDate from);

    /** One User-Agent of an address, its days added up. */
    record Agent(String agentHash, long requests, long blocked, Instant first, Instant last) {
    }

    /** The User-Agents of an address since the day, most requests first. */
    @Query("select new com.javaboard.repository.analytics.UserAgentIpStatRepository$Agent(s.agentHash, sum(s.requestCount), "
            + "sum(s.blockedCount), min(s.firstSeenAt), max(s.lastSeenAt)) from UserAgentIpStat s "
            + "where s.ipAddress = :ip and s.statDate >= :from group by s.agentHash "
            + "order by sum(s.requestCount) desc, s.agentHash limit :max")
    List<Agent> agentsOf(@Param("ip") String ipAddress, @Param("from") LocalDate from, @Param("max") int max);

    @Modifying
    @Query("delete from UserAgentIpStat s where s.statDate < :before")
    int deleteBefore(@Param("before") LocalDate before);
}
