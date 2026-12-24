package com.javaboard.repository.report;

import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.report.MyReportRow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface BoardReportRepository extends JpaRepository<BoardReport, Long> {

    boolean existsByTargetTypeAndTargetIdAndReporterId(ReportTarget targetType, Long targetId, Long reporterId);

    /**
     * Reports of one board, or of all boards when {@code boardId} is null, of one status or all ({@code status} null),
     * in the page's order.
     */
    @Query("select r from BoardReport r where (:boardId is null or r.boardId = :boardId) "
            + "and (:status is null or r.status = :status)")
    Page<BoardReport> page(@Param("boardId") Long boardId, @Param("status") ReportStatus status, Pageable pageable);

    /** Whether someone other than {@code userId} reported this post or a comment under it. */
    @Query("select count(r) > 0 from BoardReport r where r.boardId = :boardId and r.articleId = :articleId "
            + "and (r.reporterId is null or r.reporterId <> :userId)")
    boolean reportedByOthers(@Param("boardId") Long boardId, @Param("articleId") Long articleId, @Param("userId") Long userId);

    long countByBoardIdAndStatus(Long boardId, ReportStatus status);

    /** {@code [status, count]} of one board's reports, or of all boards when {@code boardId} is null. */
    @Query("select r.status, count(r) from BoardReport r where :boardId is null or r.boardId = :boardId group by r.status")
    List<Object[]> countByStatus(@Param("boardId") Long boardId);

    /** Sets the status of every report of this post or comment; returns how many. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BoardReport r set r.status = :status, r.handledBy = :handledBy, r.handledAt = :now "
            + "where r.targetType = :targetType and r.targetId = :targetId")
    int setStatus(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId,
                  @Param("status") ReportStatus status, @Param("handledBy") Long handledBy, @Param("now") Instant now);

    /** {@code [targetType, targetId, count]} of each of these targets (ids of either type). */
    @Query("select r.targetType, r.targetId, count(r) from BoardReport r where r.targetId in :ids "
            + "group by r.targetType, r.targetId")
    List<Object[]> countByTargets(@Param("ids") Collection<Long> ids);

    /**
     * The reports this member made, newest first, with their board's code ({@code null} for a message's, or once the
     * board is gone; only the columns the list shows).
     */
    @Query(value = "select new com.javaboard.dto.report.MyReportRow(r.targetType, r.targetSummary, r.reason, r.status, "
            + "r.createdAt, b.code, r.articleId, r.targetId) from BoardReport r left join Board b on b.id = r.boardId "
            + "where r.reporterId = :userId order by r.id desc",
            countQuery = "select count(r) from BoardReport r where r.reporterId = :userId")
    Page<MyReportRow> findByReporter(@Param("userId") Long userId, Pageable pageable);

    /** Reports this member made. */
    long countByReporterId(Long reporterId);

    /** Reports this member made since {@code since} (a day's reports). */
    long countByReporterIdAndCreatedAtGreaterThanEqual(Long reporterId, Instant since);

    /** This member's reports marked false (허위신고) since {@code since}: warnings still counted. */
    long countByReporterIdAndFalseAtGreaterThanEqual(Long reporterId, Instant since);

    /** Whether this member reported something of {@code authorId} since {@code since}. */
    boolean existsByReporterIdAndTargetAuthorIdAndCreatedAtGreaterThanEqual(Long reporterId, Long authorId, Instant since);

    /** Whether another member reported something of {@code authorId} since {@code since}, false reports left out. */
    @Query("select count(r) > 0 from BoardReport r where r.targetAuthorId = :authorId and r.createdAt >= :since "
            + "and r.falseAt is null and (r.reporterId is null or r.reporterId <> :authorId)")
    boolean reportedSince(@Param("authorId") Long authorId, @Param("since") Instant since);
}
