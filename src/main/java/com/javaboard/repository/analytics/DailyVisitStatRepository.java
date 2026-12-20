package com.javaboard.repository.analytics;

import com.javaboard.domain.analytics.DailyVisitStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface DailyVisitStatRepository extends JpaRepository<DailyVisitStat, LocalDate> {

    /** Adds visitors (of them {@code members} members) to a day; 0 when the day has no row yet. */
    @Modifying
    @Query("update DailyVisitStat s set s.uniqueVisitors = s.uniqueVisitors + :visitors, "
            + "s.loggedInVisitors = s.loggedInVisitors + :members, s.updatedAt = :now where s.statDate = :day")
    int addVisitors(@Param("day") LocalDate day, @Param("visitors") long visitors, @Param("members") long members,
                    @Param("now") Instant now);

    /** Raises the day's peak to {@code online} when it is higher; 0 when it is not or the day has no row yet. */
    @Modifying
    @Query("update DailyVisitStat s set s.peakOnline = :online, s.peakOnlineAt = :now, s.updatedAt = :now "
            + "where s.statDate = :day and s.peakOnline < :online")
    int raisePeak(@Param("day") LocalDate day, @Param("online") long online, @Param("now") Instant now);

    List<DailyVisitStat> findByStatDateBetweenOrderByStatDateAsc(LocalDate from, LocalDate to);

    @Query("select coalesce(sum(s.uniqueVisitors), 0) from DailyVisitStat s where s.statDate between :from and :to")
    long sumBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(sum(s.uniqueVisitors), 0) from DailyVisitStat s")
    long sumAll();

    DailyVisitStat findFirstByOrderByUniqueVisitorsDescStatDateDesc();
}
