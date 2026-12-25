package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.service.board.ArticleRepliedEvent;
import com.javaboard.service.board.BoardManagersToldEvent;
import com.javaboard.service.board.BoardWorkDoneEvent;
import com.javaboard.service.board.comment.CommentTextChangedEvent;
import com.javaboard.service.board.comment.CommentWrittenEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Turns comments and reply posts into notifications, in the same transaction (a notification goes with the comment or
 * reply that caused it): a comment on one's post; a reply to one's comment (the post's author, when someone else, gets
 * a comment notification too, never two); a reply post under one's post; a new question or report for a board's
 * managers, read once one of them has dealt with it. What a notification quotes of a comment follows the comment when it
 * is edited or made secret.
 */
@Component
public class PostNotifications {

    private final NotificationService notifications;

    public PostNotifications(NotificationService notifications) {
        this.notifications = notifications;
    }

    @EventListener
    public void onCommentWritten(CommentWrittenEvent event) {
        var link = PostLinks.comment(event.boardCode(), event.articleId(), event.commentId());
        if (event.reply()) {
            notifications.notify(event.parentAuthorId(), NotificationType.COMMENT_REPLY, event.authorId(),
                    event.commentId(), link, event.content());
        }
        if (!event.reply() || !Objects.equals(event.articleAuthorId(), event.parentAuthorId())) {
            notifications.notify(event.articleAuthorId(), NotificationType.COMMENT, event.authorId(), event.commentId(),
                    link, event.content());
        }
    }

    @EventListener
    public void onCommentTextChanged(CommentTextChangedEvent event) {
        notifications.requote(event.commentId(), event.content());
    }

    @EventListener
    public void onArticleReplied(ArticleRepliedEvent event) {
        notifications.notify(event.parentAuthorId(), NotificationType.ARTICLE_REPLY, event.authorId(), event.replyId(),
                "/boards/" + event.boardCode() + "/" + event.replyId(), event.title());
    }

    @EventListener
    public void onBoardManagersTold(BoardManagersToldEvent event) {
        event.managerIds().forEach(managerId -> notifications.notify(managerId, event.type(), null, event.targetId(),
                event.link(), event.summary()));
    }

    @EventListener
    public void onBoardWorkDone(BoardWorkDoneEvent event) {
        notifications.markReadForAll(event.type(), event.targetIds());
    }
}
