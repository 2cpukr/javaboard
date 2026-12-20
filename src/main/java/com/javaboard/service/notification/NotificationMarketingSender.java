package com.javaboard.service.notification;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.service.marketing.MarketingConsentNotice;
import com.javaboard.service.marketing.MarketingDelivery;
import com.javaboard.service.marketing.MarketingRecall;
import com.javaboard.service.marketing.MarketingSender;
import org.springframework.stereotype.Component;

/**
 * A site mailing by notification: the title, leading to the mailing's own page (formatted body, and for marketing the
 * unsubscribe button), as a notice ({@link NotificationType#NOTICE}) or marketing. Taking it back (회수, or a notice's
 * period ending) deletes those notifications ({@link NotificationRemoval}).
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
        notifications.notify(delivery.userId(), NotificationType.ofMailing(delivery.notice()), null, delivery.campaignId(),
                delivery.pageUrl(), delivery.title());
    }

    @Override
    public boolean remindConsent(long userId, MarketingConsentNotice.Text text, String page) {
        notifications.notify(userId, NotificationType.MARKETING_CONSENT, null, userId, page, text.subject());
        return true;
    }

    @Override
    public boolean recallable() {
        return true;
    }

    @Override
    public int recall(MarketingRecall recall, int limit) {
        return removal.removeMailing(recall.campaignId(), recall.notice(), limit);
    }
}
