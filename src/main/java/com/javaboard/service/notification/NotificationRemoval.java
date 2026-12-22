package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.repository.notification.NotificationRepository;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import com.javaboard.service.message.MessagesRecalledEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Removes notifications about things taken back (마케팅 발송 회수, a notice's period ending, a deleted comment): a notification mailing's own notifications, and
 * the message notifications of messages a mailing sent, and those quoting a comment. Members' kept unread counts go down by the unread ones removed,
 * in the caller's transaction.
 */
@Component
public class NotificationRemoval {

    private final NotificationRepository notifications;
    private final UnreadCounters counters;

    public NotificationRemoval(NotificationRepository notifications, UnreadCounters counters) {
        this.notifications = notifications;
        this.counters = counters;
    }

    /** Removes up to {@code limit} notifications of a notification mailing (a notice or marketing); returns how many. */
    public int removeMailing(Long campaignId, boolean notice, int limit) {
        return remove(notifications.findByTargets(NotificationType.ofMailing(notice), List.of(campaignId),
                Limit.of(limit)));
    }

    @EventListener
    public void onMessagesRecalled(MessagesRecalledEvent event) {
        if (!event.messageIds().isEmpty()) {
            remove(notifications.findByTargets(NotificationType.MESSAGE, event.messageIds(), Limit.unlimited()));
            remove(notifications.findByTargets(NotificationType.SITE_MESSAGE, event.messageIds(), Limit.unlimited()));
        }
    }

    /** A deleted comment's words must not stay readable in the notifications that quoted them. */
    @EventListener
    public void onCommentDeleting(CommentDeletingEvent event) {
        for (var type : NotificationType.quotingComments()) {
            remove(notifications.findByTargets(type, List.of(event.commentId()), Limit.unlimited()));
        }
    }

    private int remove(List<Object[]> rows) {
        if (rows.isEmpty()) {
            return 0;
        }
        var ids = new ArrayList<Long>(rows.size());
        var unread = new ArrayList<Long>();
        for (var row : rows) {
            ids.add((Long) row[0]);
            if (row[2] == null) {
                unread.add((Long) row[1]);
            }
        }
        counters.removed(UnreadKind.NOTIFICATION, unread);
        return notifications.deleteByIds(ids);
    }
}
