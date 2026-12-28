package com.javaboard.service.market;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.notification.NotificationRepository;
import com.javaboard.service.notification.NotificationService;
import org.springframework.data.domain.Limit;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Tells the members who commented on a 중고장터 post that its trade ended, so they need not come back to look; each once,
 * however often it is put back on sale and closed.
 */
@Component
public class TradeClosedNotifications {

    private final ArticleCommentRepository comments;
    private final NotificationService notifications;
    private final NotificationRepository told;

    public TradeClosedNotifications(ArticleCommentRepository comments, NotificationService notifications,
                                    NotificationRepository told) {
        this.told = told;
        this.comments = comments;
        this.notifications = notifications;
    }

    @EventListener
    public void onTradeClosed(TradeClosedEvent event) {
        if (event.sellerId() == null) {
            return;
        }
        var link = PostLinks.post(event.board().getCode(), event.articleId());
        var before = told.findByTargets(NotificationType.TRADE_CLOSED, List.of(event.articleId()), Limit.unlimited())
                .stream().map(row -> (Long) row[1]).collect(Collectors.toSet());
        for (var memberId : comments.findCommenters(event.board().getId(), event.articleId())) {
            if (before.contains(memberId)) {
                continue;
            }
            notifications.notify(memberId, NotificationType.TRADE_CLOSED, event.sellerId(), event.articleId(), link,
                    event.status().label());
        }
    }
}
