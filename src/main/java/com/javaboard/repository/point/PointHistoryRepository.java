package com.javaboard.repository.point;

import com.javaboard.domain.point.PointHistory;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface PointHistoryRepository extends JpaRepository<PointHistory, Long> {

    /**
     * The member's entries with points left, those expiring first (never-expiring last), the order they are spent in:
     * the first {@code limit}.
     */
    @Query("SELECT h FROM PointHistory h WHERE h.user.id = :userId AND h.remainingPoints > 0 "
            + "ORDER BY CASE WHEN h.expiresAt IS NULL THEN 1 ELSE 0 END, h.expiresAt, h.id")
    List<PointHistory> findSpendable(@Param("userId") Long userId, Limit limit);

    /** {@link #findSpendable} for several members at once, member by member. */
    @Query("SELECT h FROM PointHistory h WHERE h.user.id IN :userIds AND h.remainingPoints > 0 "
            + "ORDER BY h.user.id, CASE WHEN h.expiresAt IS NULL THEN 1 ELSE 0 END, h.expiresAt, h.id")
    List<PointHistory> findSpendableOf(@Param("userIds") Collection<Long> userIds);

    /** Marks these entries as spent up. */
    @Modifying
    @Query("UPDATE PointHistory h SET h.remainingPoints = 0 WHERE h.id IN :ids")
    int spendUp(@Param("ids") Collection<Long> ids);

    /** What the member still holds from one reason and target (its grants less what was taken back). */
    @Query("SELECT COALESCE(SUM(h.deltaPoints), 0) FROM PointHistory h WHERE h.user.id = :userId "
            + "AND h.refType = :refType AND h.refId = :refId AND h.refAction = :refAction")
    long sumFor(@Param("userId") Long userId, @Param("refType") String refType, @Param("refId") String refId,
                @Param("refAction") String refAction);

    @Query("SELECT COUNT(h) FROM PointHistory h WHERE h.user.id = :userId AND h.refAction = :refAction "
            + "AND h.createdAt >= :since")
    long countSince(@Param("userId") Long userId, @Param("refAction") String refAction, @Param("since") Instant since);

    /** Members with entries whose validity ended and that were not expired yet. */
    @Query("SELECT DISTINCT h.user.id FROM PointHistory h WHERE h.expired = false AND h.expiresAt <= :now")
    List<Long> findUsersWithDue(@Param("now") Instant now, Pageable page);

    /** The member's entries whose validity ended and that were not expired yet, oldest first. */
    @Query("SELECT h FROM PointHistory h WHERE h.user.id = :userId AND h.expired = false AND h.expiresAt <= :now "
            + "ORDER BY h.expiresAt, h.id")
    List<PointHistory> findDueOf(@Param("userId") Long userId, @Param("now") Instant now);

    /** What of the member's points expires before {@code until}. */
    @Query("SELECT COALESCE(SUM(h.remainingPoints), 0) FROM PointHistory h WHERE h.user.id = :userId "
            + "AND h.expired = false AND h.expiresAt <= :until")
    long expiringBefore(@Param("userId") Long userId, @Param("until") Instant until);

    /** The member's entries newest first. */
    @Query("SELECT h FROM PointHistory h WHERE h.user.id = :userId ORDER BY h.createdAt DESC, h.id DESC")
    Page<PointHistory> findOf(@Param("userId") Long userId, Pageable page);

    /** What {@link #findNewest}, {@link #countEntries} and {@link #totals} look at: one member and/or one board (null = all), from {@code since} until before {@code until}. */
    String FILTER = "WHERE (:userId IS NULL OR h.user.id = :userId) AND (:boardId IS NULL OR h.boardId = :boardId) "
            + "AND h.createdAt >= :since AND h.createdAt < :until";

    /** Entries newest first, without counting them. */
    @Query("SELECT h FROM PointHistory h " + FILTER + " ORDER BY h.createdAt DESC, h.id DESC")
    List<PointHistory> findNewest(@Param("userId") Long userId, @Param("boardId") Long boardId,
                                  @Param("since") Instant since, @Param("until") Instant until, Pageable page);

    @Query("SELECT COUNT(h) FROM PointHistory h " + FILTER)
    long countEntries(@Param("userId") Long userId, @Param("boardId") Long boardId,
                      @Param("since") Instant since, @Param("until") Instant until);

    /** Points given and taken, and how many entries: [given, taken, entries]. */
    @Query("SELECT COALESCE(SUM(CASE WHEN h.deltaPoints > 0 THEN h.deltaPoints ELSE 0 END), 0), "
            + "COALESCE(SUM(CASE WHEN h.deltaPoints < 0 THEN h.deltaPoints ELSE 0 END), 0), COUNT(h) FROM PointHistory h "
            + FILTER)
    List<Object[]> totals(@Param("userId") Long userId, @Param("boardId") Long boardId,
                          @Param("since") Instant since, @Param("until") Instant until);
}
