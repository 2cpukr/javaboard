package com.javaboard.repository.popup;

import com.javaboard.domain.popup.PopupDailyStat;
import com.javaboard.domain.popup.PopupDailyStatId;
import com.javaboard.dto.common.DateRange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface PopupDailyStatRepository extends JpaRepository<PopupDailyStat, PopupDailyStatId> {

    /** Adds to the day's counts; 0 when the popup has no row for that day yet. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PopupDailyStat s set s.impressions = s.impressions + :impressions, s.clicks = s.clicks + :clicks, "
            + "s.hides = s.hides + :hides where s.id.popupId = :popupId and s.id.statDate = :statDate")
    int addCounts(Long popupId, LocalDate statDate, long impressions, long clicks, long hides);

    /** Every day's counts of the popup, which is deleted with them. */
    @Modifying(flushAutomatically = true)
    @Query("delete from PopupDailyStat s where s.id.popupId = :popupId")
    void deleteOf(Long popupId);

    /** Totals per popup in the period: {@code [popupId, impressions, clicks, hides]}. */
    @Query("select s.id.popupId, sum(s.impressions), sum(s.clicks), sum(s.hides) from PopupDailyStat s "
            + "where s.id.statDate between :from and :to group by s.id.popupId")
    List<Object[]> totals(LocalDate from, LocalDate to);

    /** The first and the last day the popup has counts of, both null without any. */
    @Query("select new com.javaboard.dto.common.DateRange(min(s.id.statDate), max(s.id.statDate)) from PopupDailyStat s "
            + "where s.id.popupId = :popupId")
    DateRange countedDays(Long popupId);

    @Query("select s from PopupDailyStat s where s.id.popupId = :popupId and s.id.statDate between :from and :to "
            + "order by s.id.statDate")
    List<PopupDailyStat> daily(Long popupId, LocalDate from, LocalDate to);
}
