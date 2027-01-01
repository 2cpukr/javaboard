package com.javaboard.repository.report;

import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.report.MyReportRow;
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
import java.util.Optional;

public interface BoardReportRepository extends JpaRepository<BoardReport, Long> {

    /**
     * Only the newest report of each post, comment or message, which stands for all of its reports: they are handled
     * together ({@link #setStatus}), and one that arrives afterwards is open again.
     */
    String NEWEST = " and not exists (select 1 from BoardReport newer where newer.targetType = r.targetType "
            + "and newer.targetId = r.targetId and newer.id > r.id)";

    boolean existsByTargetTypeAndTargetIdAndReporterId(ReportTarget targetType, Long targetId, Long reporterId);

    /** Whether the site's AI reported this target. */
    boolean existsByTargetTypeAndTargetIdAndByAiTrue(ReportTarget targetType, Long targetId);

    /** Whether the AI reported this target and its report does not have that status. */
    boolean existsByTargetTypeAndTargetIdAndByAiTrueAndStatusNot(ReportTarget targetType, Long targetId, ReportStatus status);

    /** Whether the AI reported something of this member's and that report does not have that status. */
    boolean existsByTargetAuthorIdAndByAiTrueAndStatusNot(Long targetAuthorId, ReportStatus status);

    /** The AI's reports of any of these targets that do not have that status. */
    List<BoardReport> findByTargetTypeAndTargetIdInAndByAiTrueAndStatusNot(ReportTarget targetType, Collection<Long> targetIds,
                                                                           ReportStatus status);

    /** Of these targets, those whose report by the AI is done: somebody looked and left it so. */
    @Query("select r.targetId from BoardReport r where r.targetType = :targetType and r.targetId in :ids and r.byAi = true "
            + "and r.status = com.javaboard.domain.report.ReportStatus.DONE")
    List<Long> findConfirmedByAi(@Param("targetType") ReportTarget targetType, @Param("ids") Collection<Long> ids);

    /** Whether the AI's report keeps this target closed. */
    boolean existsByTargetTypeAndTargetIdAndHoldsPostTrue(ReportTarget targetType, Long targetId);

    /** The AI's report that keeps this target closed. */
    Optional<BoardReport> findFirstByTargetTypeAndTargetIdAndHoldsPostTrue(ReportTarget targetType, Long targetId);

    /**
     * Lets a post or comment go that the AI's report kept closed: nothing was wrong with it ({@code NO_ACTION}, handled
     * now unless it was before); returns 0 when none did.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BoardReport r set r.holdsPost = false, "
            + "r.status = com.javaboard.domain.report.ReportStatus.NO_ACTION, r.handledAt = coalesce(r.handledAt, :now) "
            + "where r.targetType = :targetType and r.targetId = :targetId and r.holdsPost = true")
    int release(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId, @Param("now") Instant now);

    /**
     * What was reported, as its newest report: of one board, or of all boards when {@code boardId} is null, of one
     * status or all ({@code status} null), in the page's order.
     */
    @Query("select r from BoardReport r where (:boardId is null or r.boardId = :boardId) "
            + "and (:status is null or r.status = :status)" + NEWEST)
    Page<BoardReport> targets(@Param("boardId") Long boardId, @Param("status") ReportStatus status, Pageable pageable);

    /** The reports of these targets (ids of any type), newest first. */
    @Query("select r from BoardReport r where r.targetId in :ids order by r.id desc")
    List<BoardReport> findOfTargets(@Param("ids") Collection<Long> ids, Limit limit);

    /** Whether someone other than {@code userId} reported this post or a comment under it. */
    @Query("select count(r) > 0 from BoardReport r where r.boardId = :boardId and r.articleId = :articleId "
            + "and (r.reporterId is null or r.reporterId <> :userId)")
    boolean reportedByOthers(@Param("boardId") Long boardId, @Param("articleId") Long articleId, @Param("userId") Long userId);

    /** {@code [author id, time]}, the first one first: when the AI closed something of these members' that is still closed. */
    @Query("select r.targetAuthorId, r.createdAt from BoardReport r where r.targetAuthorId in :authorIds "
            + "and r.createdAt >= :since and r.holdsPost = true order by r.createdAt, r.id")
    List<Object[]> findAdvertisementTimes(@Param("authorIds") Collection<Long> authorIds, @Param("since") Instant since);

    /** How many posts and comments of the board have a report nobody has handled. */
    @Query("select count(r) from BoardReport r where r.boardId = :boardId "
            + "and r.status = com.javaboard.domain.report.ReportStatus.OPEN" + NEWEST)
    long countOpen(@Param("boardId") Long boardId);

    /** {@code [board id (null: messages), count]}: what has a report nobody has handled, of every board. */
    @Query("select r.boardId, count(r) from BoardReport r "
            + "where r.status = com.javaboard.domain.report.ReportStatus.OPEN" + NEWEST + " group by r.boardId")
    List<Object[]> countOpenByBoard();

    /** {@code [status, count]} of what was reported on one board, or on all boards when {@code boardId} is null. */
    @Query("select r.status, count(r) from BoardReport r where (:boardId is null or r.boardId = :boardId)" + NEWEST
            + " group by r.status")
    List<Object[]> countByStatus(@Param("boardId") Long boardId);

    /** How many of this target's reports nobody has handled. */
    @Query("select count(r) from BoardReport r where r.targetType = :targetType and r.targetId = :targetId "
            + "and r.status = com.javaboard.domain.report.ReportStatus.OPEN")
    long countOpenOf(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId);

    /** The reports of this target, the first one first. */
    @Query("select r.id from BoardReport r where r.targetType = :targetType and r.targetId = :targetId order by r.id")
    List<Long> findIdsOf(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId);

    /** The reports of a post and of the comments under it, the first one first. */
    @Query("select r.id from BoardReport r where r.boardId = :boardId and r.articleId = :articleId order by r.id")
    List<Long> findIdsOfArticle(@Param("boardId") Long boardId, @Param("articleId") Long articleId);

    /** Sets the status of every report of this post or comment; returns how many. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BoardReport r set r.status = :status, r.handledBy = :handledBy, r.handledAt = :now "
            + "where r.targetType = :targetType and r.targetId = :targetId")
    int setStatus(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId,
                  @Param("status") ReportStatus status, @Param("handledBy") Long handledBy, @Param("now") Instant now);

    /**
     * Sets the reports of a post and of the comments under it that are not finished (open or on hold) to {@code DONE};
     * returns how many. What the caller has loaded stays loaded: it runs while the post is being deleted.
     */
    @Modifying(flushAutomatically = true)
    @Query("update BoardReport r set r.status = com.javaboard.domain.report.ReportStatus.DONE, r.handledBy = :handledBy, "
            + "r.handledAt = :now where r.boardId = :boardId and r.articleId = :articleId and r.status in ("
            + "com.javaboard.domain.report.ReportStatus.OPEN, com.javaboard.domain.report.ReportStatus.ON_HOLD)")
    int finishOfArticle(@Param("boardId") Long boardId, @Param("articleId") Long articleId,
                        @Param("handledBy") Long handledBy, @Param("now") Instant now);

    /** {@link #finishOfArticle} for one target that is not a post. */
    @Modifying(flushAutomatically = true)
    @Query("update BoardReport r set r.status = com.javaboard.domain.report.ReportStatus.DONE, r.handledBy = :handledBy, "
            + "r.handledAt = :now where r.targetType = :targetType "
            + "and r.targetId = :targetId and r.status in ("
            + "com.javaboard.domain.report.ReportStatus.OPEN, com.javaboard.domain.report.ReportStatus.ON_HOLD)")
    int finishOf(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId,
                 @Param("handledBy") Long handledBy, @Param("now") Instant now);

    /** Sets the reports of one target that are not dismissed yet, done ones too, to {@code NO_ACTION}. */
    @Modifying(flushAutomatically = true)
    @Query("update BoardReport r set r.status = com.javaboard.domain.report.ReportStatus.NO_ACTION, r.handledBy = :handledBy, "
            + "r.handledAt = :now where r.targetType = :targetType and r.targetId = :targetId "
            + "and r.status <> com.javaboard.domain.report.ReportStatus.NO_ACTION")
    int dismissOf(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId,
                  @Param("handledBy") Long handledBy, @Param("now") Instant now);

    /** Who reported this target since then, first come first: reports of these statuses and not marked false. */
    @Query("select r.reporterId from BoardReport r where r.targetType = :targetType and r.targetId = :targetId "
            + "and r.createdAt >= :since and r.falseAt is null and r.reporterId is not null and r.status in :statuses order by r.id")
    List<Long> findCountedReporters(@Param("targetType") ReportTarget targetType, @Param("targetId") Long targetId,
                                    @Param("since") Instant since, @Param("statuses") Collection<ReportStatus> statuses);

    /** {@code [targetType, targetId, count]} of each of these targets (ids of any type). */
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

    /** Whether another member reported something of {@code authorId} since {@code since}, false reports and the AI's left out. */
    @Query("select count(r) > 0 from BoardReport r where r.targetAuthorId = :authorId and r.createdAt >= :since "
            + "and r.falseAt is null and r.byAi = false and (r.reporterId is null or r.reporterId <> :authorId)")
    boolean reportedSince(@Param("authorId") Long authorId, @Param("since") Instant since);
}
