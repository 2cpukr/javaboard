package com.javaboard.service.report;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "삭제" in a board's report list: deletes the reported post or comment as the 삭제 on its page does (the same rules,
 * e.g. not a post with replies), which finishes its reports, and those of the manager's own post or comment too.
 */
@Service
public class ReportedDeletion {

    private final ReportHandlingService handling;
    private final ArticleService articles;
    private final CommentService comments;

    public ReportedDeletion(ReportHandlingService handling, ArticleService articles, CommentService comments) {
        this.handling = handling;
        this.articles = articles;
        this.comments = comments;
    }

    /** Deletes what the report on {@code board} is about and returns its kind; another board's report is not found. */
    @Transactional
    public ReportTarget delete(Board board, Long reportId, Long memberId, BoardPermissions permissions) {
        BoardAccess.require(permissions.manage(), ReportHandlingService.DENIED);
        var report = handling.on(board, reportId);
        var articleId = report.getArticleId();
        var commentId = report.getTargetType() == ReportTarget.COMMENT ? report.getTargetId() : null;
        if (commentId == null) {
            articles.delete(board, articleId, memberId, permissions);
        } else {
            comments.delete(board, articleId, commentId, memberId, permissions);
        }
        handling.finishDeleted(board.getId(), articleId, commentId, memberId);
        return report.getTargetType();
    }
}
