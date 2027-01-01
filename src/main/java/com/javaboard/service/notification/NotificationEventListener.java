package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.service.member.verification.MemberMailBouncedEvent;
import com.javaboard.service.message.MessageOpenedEvent;
import com.javaboard.service.message.MessageSentEvent;
import com.javaboard.service.point.PointGrantedEvent;
import com.javaboard.service.point.gift.PointGiftedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.javaboard.service.member.level.MemberLevelGuard;

/**
 * Turns what happens in messages and points into notifications, in the same transaction (a notification goes with
 * the message that caused it): a received message; points an administrator gave; points another member gave. Comments and reply posts are told by
 * the board module ({@code service.board.PostNotifications}). Opening a received message marks its notification read.
 * A level-1 member, who may not open messages, gets no notification (or push) of one; the message waits in the inbox.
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
    public void onMailBounced(MemberMailBouncedEvent event) {
        notifications.notify(event.userId(), NotificationType.MAIL_BOUNCED, null, event.userId(), "/my", event.bounce().label());
    }

    @EventListener
    public void onPointGranted(PointGrantedEvent event) {
        notifications.notify(event.userId(), NotificationType.POINT, event.adminUserId(), event.historyId(), "/my/points",
                (event.points() > 0 ? "+" : "") + event.points() + "점, " + event.reason());
    }

    @EventListener
    public void onPointGifted(PointGiftedEvent event) {
        notifications.notify(event.receiverId(), NotificationType.POINT_GIFT, event.giverId(), event.historyId(),
                "/my/points", String.format("+%,d점", event.points()));
    }
}
