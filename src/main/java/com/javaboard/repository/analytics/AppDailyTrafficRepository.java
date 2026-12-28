package com.javaboard.repository.analytics;

import com.javaboard.domain.analytics.AppDailyTraffic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface AppDailyTrafficRepository extends JpaRepository<AppDailyTraffic, Long> {

    /** Adds to a platform's day; 0 when it has no row yet. */
    @Modifying
    @Query("update AppDailyTraffic t set t.requestCount = t.requestCount + :requests, t.sentBytes = t.sentBytes + :bytes, "
            + "t.visitorCount = t.visitorCount + :visitors where t.statDate = :day and t.platform = :platform")
    int add(@Param("day") LocalDate day, @Param("platform") String platform, @Param("requests") long requests,
            @Param("bytes") long bytes, @Param("visitors") long visitors);

    List<AppDailyTraffic> findByStatDateBetween(LocalDate from, LocalDate to);
}
