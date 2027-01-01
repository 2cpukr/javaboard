package com.javaboard.repository.banner;

import com.javaboard.domain.banner.BannerDailyStat;
import com.javaboard.domain.banner.BannerDailyStatId;
import com.javaboard.dto.common.DateRange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface BannerDailyStatRepository extends JpaRepository<BannerDailyStat, BannerDailyStatId> {

    /** Adds to the day's counts in the place {@code slot}; 0 when the banner has no row for that day and place yet. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BannerDailyStat s set s.impressions = s.impressions + :impressions, s.clicks = s.clicks + :clicks "
            + "where s.id.bannerId = :bannerId and s.id.statDate = :statDate and s.id.slot = :slot")
    int addCounts(Long bannerId, LocalDate statDate, String slot, long impressions, long clicks);

    /** The past counts of the group {@code groupId} go by its new name. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BannerDailyStat s set s.groupName = :name where s.groupId = :groupId")
    void renameGroup(Long groupId, String name);

    /** Totals per banner, the group it was in and the place, in the period: {@code [bannerId, groupName, slot, impressions, clicks]}. */
    @Query("select s.id.bannerId, s.groupName, s.id.slot, sum(s.impressions), sum(s.clicks) from BannerDailyStat s "
            + "where s.id.statDate between :from and :to group by s.id.bannerId, s.groupName, s.id.slot order by s.groupName")
    List<Object[]> totals(LocalDate from, LocalDate to);

    /** Each banner's counts in the group it was in and the days it has any, in the period. */
    @Query("select new com.javaboard.repository.banner.BannerDailyStatRepository$Days(s.groupId, count(distinct s.id.statDate), "
            + "sum(s.impressions), sum(s.clicks)) from BannerDailyStat s where s.id.statDate between :from and :to "
            + "and s.groupId is not null group by s.groupId, s.id.bannerId")
    List<Days> days(LocalDate from, LocalDate to);

    record Days(Long groupId, long days, long impressions, long clicks) {
    }

    /** The first and the last day the banner has counts of, both null without any. */
    @Query("select new com.javaboard.dto.common.DateRange(min(s.id.statDate), max(s.id.statDate)) from BannerDailyStat s "
            + "where s.id.bannerId = :bannerId")
    DateRange countedDays(Long bannerId);

    @Query("select s from BannerDailyStat s where s.id.bannerId = :bannerId and s.id.statDate between :from and :to "
            + "order by s.id.statDate")
    List<BannerDailyStat> daily(Long bannerId, LocalDate from, LocalDate to);
}
