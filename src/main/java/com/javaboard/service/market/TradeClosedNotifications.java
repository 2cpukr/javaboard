package com.javaboard.service.market;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.service.notification.NotificationService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Tells the members who commented on a 중고장터 post that its trade ended, so they need not come back to look. */
@Component
public class TradeClosedNotifications {

    private final ArticleCommentRepository comments;
    private final NotificationService notifications;

    public TradeClosedNotifications(ArticleCommentRepository comments, NotificationService notifications) {
        this.comments = comments;
        this.notifications = notifications;
    }

    @EventListener
    public void onTradeClosed(TradeClosedEvent event) {
        if (event.sellerId() == null) {
            return;
        }
        var link = PostLinks.post(event.board().getCode(), event.articleId());
        for (var memberId : comments.findCommenters(event.board().getId(), event.articleId())) {
            notifications.notify(memberId, NotificationType.TRADE_CLOSED, event.sellerId(), event.articleId(), link,
                    event.status().label());
        }
    }
}
