package com.javaboard.service.board.inquiry;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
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

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Tells a board's managers of a new question ({@link InquiryBoards}, {@link NotificationType#INQUIRY}: its title, not who
 * asked), and once more when its author comments again after an answer; and, once someone else commented on it or
 * nothing waits any more, that it needs nobody, in the same transactions. The number in their menu ({@link BoardTodos})
 * follows at once. A notice on such a board is no question.
 */
@Component
class InquiryNotices {

    /** What the notification says under the question's title when the question is not new. */
    static final String AFTER_ANSWER = "답변을 받고 댓글을 남겼습니다.";

    private final InquiryBoards boards;
    private final ArticleRepository articles;
    private final ArticleSummaryRepository summaries;
    private final BoardManagers managers;
    private final BoardTodos todos;

    InquiryNotices(InquiryBoards boards, ArticleRepository articles, ArticleSummaryRepository summaries,
                   BoardManagers managers, BoardTodos todos) {
        this.boards = boards;
        this.articles = articles;
        this.summaries = summaries;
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
            managers.tell(board.getId(), NotificationType.INQUIRY, Collections.singleton(event.memberId()), event.articleId(),
                    PostLinks.post(board.getCode(), event.articleId()), null);
        }
    }

    /**
     * An answer, or the author's own words: those are a question again when it was answered until then (its managers
     * hear of the first only, and the one whose comment is replied to hears of that reply already).
     */
    @EventListener
    public void onCommentWritten(CommentWrittenEvent event) {
        if (!boards.contains(event.boardId())) {
            return;
        }
        if (!Objects.equals(event.authorId(), event.articleAuthorId())) {
            managers.done(NotificationType.INQUIRY, List.of(event.articleId()));
            todos.changed();
        } else if (summaries.isAnsweredWithout(event.boardId(), event.articleId(), event.commentId())) {
            managers.tell(event.boardId(), NotificationType.INQUIRY, Arrays.asList(event.authorId(), event.parentAuthorId()),
                    event.articleId(), PostLinks.comment(event.boardCode(), event.articleId(), event.commentId()), AFTER_ANSWER);
            todos.changed();
        }
    }

    /** The author takes back what they asked after the answer: nothing waits any more. */
    @EventListener
    public void onCommentDeleting(CommentDeletingEvent event) {
        if (boards.contains(event.boardId())) {
            if (summaries.isAnsweredWithout(event.boardId(), event.articleId(), event.commentId())) {
                managers.done(NotificationType.INQUIRY, List.of(event.articleId()));
            }
            todos.changed();
        }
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
