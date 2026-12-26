package com.javaboard.repository.analytics;

import com.javaboard.domain.analytics.UserAgentDailyStat;
import com.javaboard.dto.analytics.AgentDayTotal;
import com.javaboard.dto.analytics.AgentTotal;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface UserAgentDailyStatRepository extends JpaRepository<UserAgentDailyStat, Long> {

    /** Adds to a User-Agent's day; 0 when it has no row yet. */
    @Modifying
    @Query("update UserAgentDailyStat s set s.requestCount = s.requestCount + :requests, "
            + "s.blockedCount = s.blockedCount + :blocked where s.statDate = :day and s.agentHash = :hash")
    int addCounts(@Param("day") LocalDate day, @Param("hash") String hash, @Param("requests") long requests,
                  @Param("blocked") long blocked);

    @Query("select new com.javaboard.dto.analytics.AgentDayTotal(s.statDate, sum(s.requestCount), sum(s.blockedCount), "
            + "count(s)) from UserAgentDailyStat s where s.statDate between :from and :to "
            + "group by s.statDate order by s.statDate")
    List<AgentDayTotal> dailyTotals(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Different User-Agents of a period; written so that PostgreSQL gathers them (a year 0.05 s) and does not sort (0.3 s). */
    @Query("select count(*) from (select distinct s.agentHash as hash from UserAgentDailyStat s "
            + "where s.statDate between :from and :to) d")
    long countAgents(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** The User-Agents with the most requests in a period, most first. */
    @Query("select new com.javaboard.dto.analytics.AgentTotal(max(s.id), max(s.userAgent), sum(s.requestCount), sum(s.blockedCount)) "
            + "from UserAgentDailyStat s where s.statDate between :from and :to "
            + "group by s.agentHash order by sum(s.requestCount) desc, max(s.userAgent)")
    List<AgentTotal> topAgents(@Param("from") LocalDate from, @Param("to") LocalDate to, Pageable page);

    /** The newest row of a User-Agent since the day. */
    Optional<UserAgentDailyStat> findFirstByStatDateGreaterThanEqualAndAgentHashOrderByStatDateDesc(LocalDate from, String agentHash);

    /** One User-Agent's days since then added up; {@code null} without any. */
    @Query("select new com.javaboard.dto.analytics.AgentTotal(max(s.id), max(s.userAgent), sum(s.requestCount), sum(s.blockedCount)) "
            + "from UserAgentDailyStat s where s.statDate >= :from and s.agentHash = :hash group by s.agentHash")
    Optional<AgentTotal> totalOf(@Param("from") LocalDate from, @Param("hash") String hash);

    @Modifying
    @Query("delete from UserAgentDailyStat s where s.statDate < :before")
    int deleteBefore(@Param("before") LocalDate before);
}
