package com.javaboard.repository.banner;

import com.javaboard.domain.banner.BannerDailyStat;
import com.javaboard.domain.banner.BannerDailyStatId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface BannerDailyStatRepository extends JpaRepository<BannerDailyStat, BannerDailyStatId> {

    /** Adds to the day's counts; 0 when the banner has no row for that day yet. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BannerDailyStat s set s.impressions = s.impressions + :impressions, s.clicks = s.clicks + :clicks "
            + "where s.id.bannerId = :bannerId and s.id.statDate = :statDate")
    int addCounts(Long bannerId, LocalDate statDate, long impressions, long clicks);

    /** Totals per banner in the period: {@code [bannerId, impressions, clicks]}. */
    @Query("select s.id.bannerId, sum(s.impressions), sum(s.clicks) from BannerDailyStat s "
            + "where s.id.statDate between :from and :to group by s.id.bannerId")
    List<Object[]> totals(LocalDate from, LocalDate to);

    @Query("select s from BannerDailyStat s where s.id.bannerId = :bannerId and s.id.statDate between :from and :to "
            + "order by s.id.statDate")
    List<BannerDailyStat> daily(Long bannerId, LocalDate from, LocalDate to);
}
