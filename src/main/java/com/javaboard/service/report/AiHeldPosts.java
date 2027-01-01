package com.javaboard.service.report;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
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
 * Posts the AI closed as secret because it is nearly sure they are advertisements ({@link AiReports}). The author is
 * told, and may say on the post that it is none ({@link #object}), but cannot open it. Whoever
 * opens it on the post, or says 조치 불필요 to its report, lets it go for good, since the AI looks at no post it reported
 * before.
 */
@Component
public class AiHeldPosts implements AiHold {

    /** What the author reads over a closed post or comment. */
    public enum Note {
        /** Nobody has decided yet: they may answer. */
        CLOSED,
        /** They have answered. */
        OBJECTED,
        /** An administrator or manager looked at it and left it closed. */
        CONFIRMED;

        /** @param report the AI's report that keeps it closed */
        static Note of(BoardReport report) {
            return report.getStatus() == ReportStatus.DONE ? CONFIRMED : report.getObjectedAt() != null ? OBJECTED : CLOSED;
        }
    }

    private final BoardReportRepository reports;
    private final ArticleRepository articles;
    private final ArticleService service;
    private final NotificationService notifications;
    private final BoardManagers managers;
    private final BoardTodos todos;

    AiHeldPosts(BoardReportRepository reports, ArticleRepository articles, ArticleService service,
                NotificationService notifications, BoardManagers managers, BoardTodos todos) {
        this.todos = todos;
        this.reports = reports;
        this.articles = articles;
        this.service = service;
        this.notifications = notifications;
        this.managers = managers;
    }

    /** Closes a post whose report ({@code holdsPost}) is being made, and tells its author. */
    void close(Board board, Article article, int score) {
        service.markSecretBySite(board, article.getId(), null, true, "by=ai, score=" + score);
        tell(NotificationType.POST_CLOSED, board, article);
    }

    private boolean holds(Long articleId) {
        return reports.existsByTargetTypeAndTargetIdAndHoldsPostTrue(ReportTarget.ARTICLE, articleId);
    }

    /** For the author's own secret post; {@code null} when the AI does not keep it closed. */
    @Transactional(readOnly = true)
    public Note note(Long articleId) {
        return holding(articleId).map(Note::of).orElse(null);
    }

    /** The author says it is no advertisement: the board's managers are told again, and the report says so. */
    @Transactional
    public void object(Board board, Long articleId, Long memberId) {
        var article = articles.findById(articleId).filter(found -> found.getBoard().getId().equals(board.getId())
                && found.isWrittenBy(memberId)).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
        var report = holding(articleId).filter(found -> found.getStatus() != ReportStatus.DONE)
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "이미 관리자가 확인한 글입니다."));
        if (report.getObjectedAt() == null) {
            report.object(Instant.now());
            managers.tell(board.getId(), NotificationType.REPORT, List.of(memberId), report.getId(),
                    "/boards/" + board.getCode() + "/reports", "광고가 아니라고 함: " + article.getTitle());
        }
    }

    @Override
    public ReportTarget target() {
        return ReportTarget.ARTICLE;
    }

    @Override
    public void cleared(Long id, Long memberId) {
        if (holds(id)) {
            // Opening it lets it go (onFlagsChanged).
            articles.findById(id).filter(Article::isSecret).ifPresent(article ->
                    service.markSecretBySite(boardOf(article), id, memberId, false, "report=cleared"));
        }
    }

    /** Where authors choose, an edit without the 비밀글 tick would open it. */
    @EventListener
    public void onSaved(ArticleSavedEvent event) {
        if (!event.created() && event.board().getSecretMode().authorChooses() && !event.form().isSecret() && holds(event.articleId())) {
            service.markSecretBySite(event.board(), event.articleId(), null, true, "by=ai, edited=true");
        }
    }

    /** A moderator opened it: on the post, in 게시판 관리 or with its report. */
    @EventListener
    public void onFlagsChanged(ArticleFlagsChangedEvent event) {
        if (holds(event.articleId())) {
            articles.findById(event.articleId()).filter(article -> !article.isSecret()).ifPresent(article -> {
                var board = boardOf(article);
                reports.release(ReportTarget.ARTICLE, article.getId(), Instant.now());
                handled(article.getId());
                tell(NotificationType.POST_REOPENED, board, article);
            });
        }
    }

    /** Nobody has to look at its reports any more. */
    private void handled(Long articleId) {
        managers.done(NotificationType.REPORT, reports.findIdsOf(ReportTarget.ARTICLE, articleId));
        todos.changed();
    }

    private Optional<BoardReport> holding(Long articleId) {
        return reports.findFirstByTargetTypeAndTargetIdAndHoldsPostTrue(ReportTarget.ARTICLE, articleId);
    }

    /** Read whole, since what follows clears what the session has loaded. */
    private static Board boardOf(Article article) {
        return Hibernate.unproxy(article.getBoard(), Board.class);
    }

    private void tell(NotificationType type, Board board, Article article) {
        notifications.notify(article.getAuthorId(), type, null, article.getId(),
                "/boards/" + board.getCode() + "/" + article.getId(), null);
    }
}
