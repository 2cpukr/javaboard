package com.javaboard.domain.report;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.common.Summary;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * A member's report (신고) of a post, a comment or a received message (V17, V75 {@code board_reports}): the reason picked (as it read then, or
 * {@code null} for "기타"), what they typed, and the start of what was reported. Kept after the post or comment is
 * deleted; a purged member's ids are set to {@code null}. Handled through its {@link ReportStatus} (V55), with who set it
 * last and when. The site's AI reports too ({@link #isByAi}, V190), without a reporter.
 */
@Entity
@Table(name = "board_reports", uniqueConstraints =
        @UniqueConstraint(name = "uk_board_reports_once", columnNames = {"target_type", "target_id", "reporter_id"}))
public class BoardReport {

    /** The longest {@link #getTargetSummary() summary} kept. */
    public static final int SUMMARY_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code null} for a message's report (V75). */
    @Column(name = "board_id")
    private Long boardId;

    @Column(name = "article_id")
    private Long articleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 10)
    private ReportTarget targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "target_author_id")
    private Long targetAuthorId;

    @Column(name = "target_summary", nullable = false, length = SUMMARY_LENGTH)
    private String targetSummary;

    @Column(name = "reporter_id")
    private Long reporterId;

    /** Made by the site's AI, not by a member: {@link #reporterId} is then {@code null}. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "by_ai", nullable = false, updatable = false)
    private boolean byAi;

    /** The AI closed the post or comment as secret with this report, and its author may not open it until somebody who decides does. */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "holds_post", nullable = false)
    private boolean holdsPost;

    /** When the author said that what the AI closed is no advertisement. */
    @Column(name = "objected_at")
    private Instant objectedAt;

    @Column(length = 50)
    private String reason;

    @Column(length = 500)
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Set for every report of the same target at once ({@code BoardReportRepository.setStatus}). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReportStatus status = ReportStatus.OPEN;

    @Column(name = "handled_by")
    private Long handledBy;

    @Column(name = "handled_at")
    private Instant handledAt;

    /** When an administrator marked it false (허위신고, V75), a warning to the reporter; {@code null} otherwise. */
    @Column(name = "false_at")
    private Instant falseAt;

    @Column(name = "false_by")
    private Long falseBy;

    protected BoardReport() {
    }

    /** A report of a post. */
    public static BoardReport of(Article article, Long reporterId, String reason, String detail) {
        return new BoardReport(article.getBoard().getId(), article.getId(), ReportTarget.ARTICLE, article.getId(),
                article.getAuthorId(), article.getTitle(), reporterId, reason, detail);
    }

    /** The AI's report of a post, with its own words for why; {@code holds}: it closes the post too. */
    public static BoardReport byAi(Article article, String reason, String why, boolean holds) {
        return of(article, null, reason, why).byAi(holds);
    }

    /** {@link #byAi(Article, String, String, boolean)} of a comment. */
    public static BoardReport byAi(ArticleComment comment, String reason, String why, boolean holds) {
        return of(comment, null, reason, why).byAi(holds);
    }

    private BoardReport byAi(boolean holds) {
        this.byAi = true;
        this.holdsPost = holds;
        return this;
    }

    /** A report of a comment. */
    public static BoardReport of(ArticleComment comment, Long reporterId, String reason, String detail) {
        var article = comment.getArticle();
        return new BoardReport(article.getBoard().getId(), article.getId(), ReportTarget.COMMENT, comment.getId(),
                comment.getAuthorId(), comment.getContent(), reporterId, reason, detail);
    }

    /** A report of a received message: its sender is the author, its title and text the summary. */
    public static BoardReport ofMessage(Long messageId, Long senderId, String title, String content, Long reporterId,
                                        String reason, String detail) {
        return new BoardReport(null, null, ReportTarget.MESSAGE, messageId, senderId, title + " - " + content,
                reporterId, reason, detail);
    }

    /** A report of something outside the boards ({@code ReportedKind}), made without a reason. */
    public static BoardReport ofKind(ReportTarget kind, Long id, Long authorId, String summary, Long reporterId) {
        return new BoardReport(null, null, kind, id, authorId, summary, reporterId, null, null);
    }

    private BoardReport(Long boardId, Long articleId, ReportTarget targetType, Long targetId, Long targetAuthorId,
                        String summary, Long reporterId, String reason, String detail) {
        this.boardId = boardId;
        this.articleId = articleId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.targetAuthorId = targetAuthorId;
        this.targetSummary = Summary.of(summary, SUMMARY_LENGTH);
        this.reporterId = reporterId;
        this.reason = reason;
        this.detail = detail;
    }

    /** Marks the report false by administrator {@code by}, or takes the mark away ({@code by} null). */
    public void markFalse(Long by, Instant now) {
        this.falseBy = by;
        this.falseAt = by == null ? null : now;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getBoardId() { return boardId; }
    public Long getArticleId() { return articleId; }
    public ReportTarget getTargetType() { return targetType; }
    public Long getTargetId() { return targetId; }
    public Long getTargetAuthorId() { return targetAuthorId; }
    public ReportStatus getStatus() { return status; }
    public Long getHandledBy() { return handledBy; }
    public Instant getHandledAt() { return handledAt; }
    public String getTargetSummary() { return targetSummary; }
    public Long getReporterId() { return reporterId; }
    public boolean isByAi() { return byAi; }
    public boolean isHoldsPost() { return holdsPost; }
    public Instant getObjectedAt() { return objectedAt; }

    public void object(Instant now) { this.objectedAt = now; }

    public String getReason() { return reason; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getFalseAt() { return falseAt; }
    public boolean isFalseReport() { return falseAt != null; }
}
