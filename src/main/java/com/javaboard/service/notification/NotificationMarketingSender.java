package com.javaboard.service.notification;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.service.marketing.MarketingDelivery;
import com.javaboard.service.marketing.MarketingRecall;
import com.javaboard.service.marketing.MarketingSender;
import org.springframework.stereotype.Component;

/**
 * Marketing by notification: the title, leading to the mailing's own page (formatted body, unsubscribe button). Taking
 * it back (회수) deletes those notifications ({@link NotificationRemoval}).
 */
@Component
class NotificationMarketingSender implements MarketingSender {

    private final NotificationService notifications;
    private final NotificationRemoval removal;

    NotificationMarketingSender(NotificationService notifications, NotificationRemoval removal) {
        this.notifications = notifications;
        this.removal = removal;
    }

    @Override
    public MarketingChannel channel() {
        return MarketingChannel.NOTIFICATION;
    }

    @Override
    public void send(MarketingDelivery delivery) {
        notifications.notify(delivery.userId(), NotificationType.MARKETING, null, delivery.campaignId(),
                delivery.pageUrl(), delivery.title());
    }

    @Override
    public boolean recallable() {
        return true;
    }

    @Override
    public int recall(MarketingRecall recall, int limit) {
        return removal.removeMarketing(recall.campaignId(), limit);
    }
}
