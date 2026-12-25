package com.javaboard.service.board.inquiry;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentWrittenEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Tells a board's managers of a new question ({@link InquiryBoards}, {@link NotificationType#INQUIRY}: its title, not who
 * asked) and, once someone else commented on it or it is gone, that it needs nobody any more, in the same transactions;
 * the number in their menu ({@link BoardTodos}) follows at once. A notice on such a board is no question.
 */
@Component
class InquiryNotices {

    private final InquiryBoards boards;
    private final ArticleRepository articles;
    private final BoardManagers managers;
    private final BoardTodos todos;

    InquiryNotices(InquiryBoards boards, ArticleRepository articles, BoardManagers managers, BoardTodos todos) {
        this.boards = boards;
        this.articles = articles;
        this.managers = managers;
        this.todos = todos;
    }

    @EventListener
    @Order(ArticleSavedEvent.AFTER_FILES)
    public void onArticleSaved(ArticleSavedEvent event) {
        var board = event.board();
        if (!boards.contains(board.getId())) {
            return;
        }
        todos.changed();
        // The post just written is at hand in this transaction, so finding it asks the database nothing.
        if (event.created() && articles.findById(event.articleId()).filter(question -> !question.isNotice()).isPresent()) {
            managers.tell(board.getId(), NotificationType.INQUIRY, event.memberId(), event.articleId(),
                    PostLinks.post(board.getCode(), event.articleId()), null);
        }
    }

    @EventListener
    public void onCommentWritten(CommentWrittenEvent event) {
        if (boards.contains(event.boardId()) && !Objects.equals(event.authorId(), event.articleAuthorId())) {
            managers.done(NotificationType.INQUIRY, List.of(event.articleId()));
            todos.changed();
        }
    }

    @EventListener
    public void onCommentDeleting(CommentDeletingEvent event) {
        changed(event.boardId());
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        if (boards.contains(event.boardId())) {
            managers.done(NotificationType.INQUIRY, List.of(event.articleId()));
            todos.changed();
        }
    }

    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        changed(event.target().getId());
    }

    @EventListener
    public void onFlagsChanged(ArticleFlagsChangedEvent event) {
        changed(event.boardId());
    }

    private void changed(Long boardId) {
        if (boards.contains(boardId)) {
            todos.changed();
        }
    }
}
