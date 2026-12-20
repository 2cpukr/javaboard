package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.service.board.ArticleRepliedEvent;
import com.javaboard.service.board.CommentWrittenEvent;
import com.javaboard.service.message.MessageOpenedEvent;
import com.javaboard.service.message.MessageSentEvent;
import com.javaboard.service.point.PointGrantedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.javaboard.dto.board.PostLinks;
import com.javaboard.service.member.level.MemberLevelGuard;
import java.util.Objects;

/**
 * Turns what happens on the boards and in messages into notifications, in the same transaction (a notification goes
 * with the comment, reply or message that caused it): a received message; a comment on one's post; a reply to one's
 * comment (the post's author, when someone else, gets a comment notification too, never two); a reply post under
 * one's post; points an administrator gave. Opening a received message marks its notification read. A level-1
 * member, who may not open messages, gets no notification (or push) of one; the message waits in the inbox.
 */
@Component
public class NotificationEventListener {

    private final NotificationService notifications;
    private final MemberLevelGuard levels;

    public NotificationEventListener(NotificationService notifications, MemberLevelGuard levels) {
        this.notifications = notifications;
        this.levels = levels;
    }

    @EventListener
    public void onMessageSent(MessageSentEvent event) {
        if (levels.restricted(event.receiverId())) {
            return;
        }
        notifications.notify(event.receiverId(), NotificationType.ofMessage(event.fromSite()), event.senderId(), event.messageId(),
                "/messages/" + event.messageId(), null);
    }

    @EventListener
    public void onMessageOpened(MessageOpenedEvent event) {
        notifications.markRead(event.receiverId(), NotificationType.ofMessage(event.fromSite()), event.messageId());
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
    public void onArticleReplied(ArticleRepliedEvent event) {
        notifications.notify(event.parentAuthorId(), NotificationType.ARTICLE_REPLY, event.authorId(), event.replyId(),
                "/boards/" + event.boardCode() + "/" + event.replyId(), event.title());
    }

    @EventListener
    public void onPointGranted(PointGrantedEvent event) {
        notifications.notify(event.userId(), NotificationType.POINT, event.adminUserId(), event.historyId(), "/my/points",
                (event.points() > 0 ? "+" : "") + event.points() + "점 · " + event.reason());
    }
}
