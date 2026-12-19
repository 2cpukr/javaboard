package com.javaboard.repository.board;

import com.javaboard.domain.board.BoardReport;
import com.javaboard.domain.board.ReportStatus;
import com.javaboard.domain.board.ReportTarget;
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

    /** The reports this member made, newest first, with their board's code (only the columns the list shows). */
    @Query(value = "select new com.javaboard.dto.report.MyReportRow(r.targetType, r.targetSummary, r.reason, r.status, "
            + "r.createdAt, b.code, r.articleId, r.targetId) from BoardReport r, Board b "
            + "where b.id = r.boardId and r.reporterId = :userId order by r.id desc",
            countQuery = "select count(r) from BoardReport r where r.reporterId = :userId")
    Page<MyReportRow> findByReporter(@Param("userId") Long userId, Pageable pageable);
}
