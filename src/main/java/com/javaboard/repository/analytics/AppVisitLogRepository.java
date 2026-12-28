package com.javaboard.repository.analytics;

import com.javaboard.domain.analytics.AppVisitLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface AppVisitLogRepository extends JpaRepository<AppVisitLog, Long> {

    @Modifying
    @Query("delete from AppVisitLog v where v.visitDate < :before")
    int deleteBefore(@Param("before") LocalDate before);
}
