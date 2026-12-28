package com.javaboard.repository.analytics;

import com.javaboard.domain.analytics.AppDailyScreen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface AppDailyScreenRepository extends JpaRepository<AppDailyScreen, Long> {

    /** The views of a platform's day, or of a platform's screen in a period. */
    record DayViews(LocalDate day, String platform, long views) {
    }

    record ScreenViews(String screen, String platform, long views) {
    }

    /** Adds to a screen's day; 0 when it has no row yet. */
    @Modifying
    @Query("update AppDailyScreen s set s.viewCount = s.viewCount + :views "
            + "where s.statDate = :day and s.platform = :platform and s.screen = :screen")
    int add(@Param("day") LocalDate day, @Param("platform") String platform, @Param("screen") String screen,
            @Param("views") long views);

    @Query("select new com.javaboard.repository.analytics.AppDailyScreenRepository$DayViews(s.statDate, s.platform, "
            + "sum(s.viewCount)) from AppDailyScreen s where s.statDate between :from and :to group by s.statDate, s.platform")
    List<DayViews> viewsByDay(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select new com.javaboard.repository.analytics.AppDailyScreenRepository$ScreenViews(s.screen, s.platform, "
            + "sum(s.viewCount)) from AppDailyScreen s where s.statDate between :from and :to group by s.screen, s.platform")
    List<ScreenViews> viewsByScreen(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
