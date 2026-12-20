package com.javaboard.repository.search;

import com.javaboard.domain.search.DailySearchStat;
import com.javaboard.domain.search.DailySearchStatId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface DailySearchStatRepository extends JpaRepository<DailySearchStat, DailySearchStatId> {

    /** One more person searched the keyword; 0 when the day has no row for it yet. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update DailySearchStat s set s.searchCount = s.searchCount + :people "
            + "where s.id.statDate = :day and s.id.boardId = :boardId and s.id.keyword = :keyword")
    int add(LocalDate day, Long boardId, String keyword, long people);

    /** Deletes the counts of the days before {@code day} (the retention period, {@code SearchStatsRetention}). */
    @Modifying
    @Query("delete from DailySearchStat s where s.id.statDate < :day")
    int deleteBefore(LocalDate day);

    /** {@code [keyword, people]} of the period, most searched first, in one board or all ({@code null}). */
    @Query("select s.id.keyword, sum(s.searchCount) from DailySearchStat s "
            + "where s.id.statDate between :from and :to and (:boardId is null or s.id.boardId = :boardId) "
            + "group by s.id.keyword order by sum(s.searchCount) desc, s.id.keyword asc")
    List<Object[]> popular(LocalDate from, LocalDate to, Long boardId, Pageable pageable);
}
