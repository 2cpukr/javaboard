package com.javaboard.service.report;

import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentEditingEvent;
import com.javaboard.service.board.comment.CommentOpeningEvent;
import com.javaboard.service.board.comment.CommentService;
import com.javaboard.service.board.comment.CommentTextChangedEvent;
import com.javaboard.service.notification.NotificationService;
import org.hibernate.Hibernate;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Comments the AI closed as secret because it is nearly sure they are advertisements, with the rules of posts
 * ({@link AiHeldPosts}): seen by their author and the board's managers only, the author is told and may say that it is
 * none, and only a moderator opens it, for good.
 */
@Component
public class AiHeldComments implements AiHold {

    private final BoardReportRepository reports;
    private final ArticleCommentRepository comments;
    private final CommentService service;
    private final NotificationService notifications;
    private final BoardManagers managers;
    private final BoardTodos todos;

    AiHeldComments(BoardReportRepository reports, ArticleCommentRepository comments, CommentService service,
                   NotificationService notifications, BoardManagers managers, BoardTodos todos) {
        this.todos = todos;
        this.reports = reports;
        this.comments = comments;
        this.service = service;
        this.notifications = notifications;
        this.managers = managers;
    }

    @Override
    public ReportTarget target() {
        return ReportTarget.COMMENT;
    }

    /** Closes a comment whose report ({@code holdsPost}) is being made, and tells its author. */
    void close(ArticleComment comment, int score) {
        var told = Told.of(comment);
        service.markSecretBySite(told.board(), comment, null, true, "by=ai, score=" + score);
        tell(NotificationType.COMMENT_CLOSED, told);
    }

    /** The author says it is no advertisement: the board's managers are told again, and the report says so. */
    @Transactional
    public void object(Board board, Long articleId, Long commentId, Long memberId) {
        var comment = comments.findOne(board.getId(), articleId, commentId)
                .filter(found -> !found.isDeleted() && found.isWrittenBy(memberId))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."));
        var report = holding(commentId).filter(found -> found.getStatus() != ReportStatus.DONE)
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "이미 관리자가 확인한 댓글입니다."));
        if (report.getObjectedAt() == null) {
            report.object(Instant.now());
            managers.tell(board.getId(), NotificationType.REPORT, List.of(memberId), report.getId(),
                    "/boards/" + board.getCode() + "/reports", "광고가 아니라고 함: " + comment.getContent());
        }
    }

    @Override
    public void cleared(Long id, Long memberId) {
        if (holding(id).isPresent()) {
            // Opening it lets it go (onChanged).
            comments.findById(id).filter(comment -> comment.isSecret() && !comment.isDeleted()).ifPresent(comment ->
                    service.markSecretBySite(boardOf(comment), comment, memberId, false, "report=cleared"));
        }
    }

    @EventListener
    public void onOpening(CommentOpeningEvent event) {
        if (holding(event.commentId()).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "AI가 광고로 보고 비밀 댓글로 바꿔서 직접 풀 수 없습니다. 광고가 아니면 \"광고가 아닙니다\"를 눌러 알려 주세요.");
        }
    }

    /** The author changes nothing of a comment the AI reported, closed or not, until somebody says nothing is wrong with it. */
    @EventListener
    public void onEditing(CommentEditingEvent event) {
        refuseReported(event.commentId(), "수정");
    }

    /** Nor do they delete it. */
    @EventListener
    public void onDeleting(CommentDeletingEvent event) {
        if (event.byAuthor()) {
            refuseReported(event.commentId(), "삭제");
        }
    }

    private void refuseReported(Long commentId, String what) {
        if (reports.existsByTargetTypeAndTargetIdAndByAiTrueAndStatusNot(ReportTarget.COMMENT, commentId, ReportStatus.NO_ACTION)) {
            throw new BusinessException(HttpStatus.CONFLICT, "광고로 신고된 댓글은 " + what + "할 수 없습니다.");
        }
    }

    /** A moderator opened it: on the post or with its report. */
    @EventListener
    public void onChanged(CommentTextChangedEvent event) {
        if (!SecretAccess.HIDDEN.equals(event.content()) && holding(event.commentId()).isPresent()) {
            comments.findById(event.commentId()).filter(comment -> !comment.isSecret()).ifPresent(comment -> {
                var told = Told.of(comment);
                reports.release(ReportTarget.COMMENT, comment.getId(), Instant.now());
                managers.done(NotificationType.REPORT, reports.findIdsOf(ReportTarget.COMMENT, comment.getId()));
                todos.changed();
                tell(NotificationType.COMMENT_REOPENED, told);
            });
        }
    }

    private Optional<BoardReport> holding(Long commentId) {
        return reports.findFirstByTargetTypeAndTargetIdAndHoldsPostTrue(ReportTarget.COMMENT, commentId);
    }

    private static Board boardOf(ArticleComment comment) {
        return Hibernate.unproxy(comment.getArticle().getBoard(), Board.class);
    }

    /** What a notification needs, read whole, since what follows clears what the session has loaded. */
    private record Told(Board board, Long articleId, Long commentId, Long authorId) {

        static Told of(ArticleComment comment) {
            return new Told(boardOf(comment), comment.getArticle().getId(), comment.getId(), comment.getAuthorId());
        }
    }

    private void tell(NotificationType type, Told told) {
        notifications.notify(told.authorId(), type, null, told.commentId(),
                PostLinks.comment(told.board().getCode(), told.articleId(), told.commentId()), null);
    }
}
