package com.javaboard.service.report;

import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Finishes the reports of a post or comment that a board manager deletes, in the same transaction, wherever they press
 * 삭제 (on the post, or moving it to another board): nobody has to set them afterwards. An author who deletes their own
 * leaves the reports as they are, so a manager still sees what was reported.
 */
@Component
class DeletedReports {

    private final ReportHandlingService handling;

    DeletedReports(ReportHandlingService handling) {
        this.handling = handling;
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        if (!event.byAuthor() && event.memberId() != null) {
            handling.finishDeleted(event.boardId(), event.articleId(), null, event.memberId());
        }
    }

    @EventListener
    public void onCommentDeleting(CommentDeletingEvent event) {
        if (!event.byAuthor()) {
            handling.finishDeleted(event.boardId(), event.articleId(), event.commentId(), event.memberId());
        }
    }
}
