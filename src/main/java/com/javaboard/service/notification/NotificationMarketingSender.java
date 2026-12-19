package com.javaboard.service.notification;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.service.marketing.MarketingDelivery;
import com.javaboard.service.marketing.MarketingSender;
import org.springframework.stereotype.Component;

/** Marketing by notification: the title, leading to the mailing's own page (formatted body, unsubscribe button). */
@Component
class NotificationMarketingSender implements MarketingSender {

    private final NotificationService notifications;

    NotificationMarketingSender(NotificationService notifications) {
        this.notifications = notifications;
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
}
