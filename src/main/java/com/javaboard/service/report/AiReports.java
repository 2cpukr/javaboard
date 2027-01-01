package com.javaboard.service.report;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Reports the site's AI makes: listed with the members' ({@link BoardReport#isByAi}), handled the same way, once for a
 * post or comment, and never counted against its author ({@link ReportLimits}).
 */
@Service
public class AiReports {

    /** The reason these reports give, with the score after it. */
    public static final String ADVERTISEMENT = "광고 의심";

    private final BoardReportRepository reports;
    private final ArticleRepository articles;
    private final BoardManagers managers;
    private final BoardTodos todos;
    private final ArticleCommentRepository comments;
    private final AiHeldPosts heldPosts;
    private final AiHeldComments heldComments;

    public AiReports(BoardReportRepository reports, ArticleRepository articles, ArticleCommentRepository comments,
                     BoardManagers managers, BoardTodos todos, AiHeldPosts heldPosts, AiHeldComments heldComments) {
        this.comments = comments;
        this.heldPosts = heldPosts;
        this.heldComments = heldComments;
        this.reports = reports;
        this.articles = articles;
        this.managers = managers;
        this.todos = todos;
    }

    /** Whether the AI reported this post or comment before, however that was handled. */
    @Transactional(readOnly = true)
    public boolean has(ReportTarget target, Long id) {
        return reports.existsByTargetTypeAndTargetIdAndByAiTrue(target, id);
    }

    /** Whether the AI ever reported something of this member's, unless nothing was wrong with it (조치 불필요). */
    @Transactional(readOnly = true)
    public boolean caught(Long memberId) {
        return reports.existsByTargetAuthorIdAndByAiTrueAndStatusNot(memberId, ReportStatus.NO_ACTION);
    }

    /**
     * Reports a post that is still there as an advertisement and tells the board's managers, unless a report of it
     * waits already.
     *
     * @param score   how sure the AI is, 0 to 100
     * @param why     the AI's own words
     * @param inPhoto what makes it one is in its photo
     * @param close   also closes it as secret, for its author and the managers only ({@link AiHeldPosts})
     */
    @Transactional
    public void advertisement(Long articleId, int score, String why, boolean inPhoto, boolean close) {
        var found = articles.findById(articleId);
        if (found.isEmpty() || has(ReportTarget.ARTICLE, articleId)) {
            return;
        }
        var article = found.get();
        boolean closes = close && !article.isSecret();
        report(article.getBoard(), BoardReport.byAi(article, reason(score, inPhoto) + (closes ? ", 비밀글로 바꿈" : ""), why, closes), "글");
        if (closes) {
            heldPosts.close(article.getBoard(), article, score);
        }
    }

    /** {@link #advertisement} for a comment ({@link AiHeldComments}). */
    @Transactional
    public void commentAdvertisement(Long commentId, int score, String why, boolean inPhoto, boolean close) {
        var found = comments.findById(commentId);
        if (found.isEmpty() || has(ReportTarget.COMMENT, commentId)) {
            return;
        }
        var comment = found.get();
        boolean closes = close && !comment.isSecret();
        report(comment.getArticle().getBoard(),
                BoardReport.byAi(comment, reason(score, inPhoto) + (closes ? ", 비밀 댓글로 바꿈" : ""), why, closes), "댓글");
        if (closes) {
            heldComments.close(comment, score);
        }
    }

    private static String reason(int score, boolean inPhoto) {
        return ADVERTISEMENT + " " + score + "점" + (inPhoto ? ", 사진" : "");
    }

    private void report(Board board, BoardReport made, String what) {
        var report = reports.saveAndFlush(made);
        todos.changed();
        if (reports.countOpenOf(report.getTargetType(), report.getTargetId()) == 1) {
            managers.tell(board.getId(), NotificationType.REPORT, List.of(), report.getId(),
                    "/boards/" + board.getCode() + "/reports", ADVERTISEMENT + " " + what + ", " + board.getName());
        }
    }
}
