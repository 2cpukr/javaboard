package com.javaboard.service.message;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.service.marketing.MarketingConsentNotice;
import com.javaboard.service.marketing.MarketingDelivery;
import com.javaboard.service.marketing.MarketingLinks;
import com.javaboard.service.marketing.MarketingRecall;
import com.javaboard.service.marketing.MarketingRefusal;
import com.javaboard.service.marketing.MarketingSender;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

/**
 * Marketing by message: the mailing's text (body and footer) from the site itself (no sender; mailings made before
 * V98 keep the member account the administrator chose). Taking
 * a mailing back (회수) deletes its messages from both boxes, with their message notifications
 * ({@link MessagesLeftInboxEvent}) and the receivers' unread counts.
 */
@Component
class MessageMarketingSender implements MarketingSender {

    private final MessageService messages;
    private final MessageRepository repository;
    private final UnreadCounters counters;
    private final ApplicationEventPublisher events;

    MessageMarketingSender(MessageService messages, MessageRepository repository, UnreadCounters counters,
                           ApplicationEventPublisher events) {
        this.messages = messages;
        this.repository = repository;
        this.counters = counters;
        this.events = events;
    }

    @Override
    public MarketingChannel channel() {
        return MarketingChannel.MESSAGE;
    }

    @Override
    public void send(MarketingDelivery delivery) {
        if (delivery.senderId() == null) {
            messages.sendFromSite(delivery.userId(), delivery.title(), delivery.text(), delivery.pageUrl());
        } else if (!messages.sendMailing(delivery.senderId(), delivery.userId(), delivery.title(), delivery.text(),
                delivery.pageUrl())) {
            throw new MarketingRefusal("보내는 회원과 차단 관계");
        }
    }

    @Override
    public boolean remindConsent(long userId, MarketingConsentNotice.Text text, String page) {
        messages.sendFromSite(userId, text.subject(), text.body(), null);
        return true;
    }

    @Override
    public boolean recallable() {
        return true;
    }

    @Override
    public int recall(MarketingRecall recall, int limit) {
        var prefix = MarketingLinks.prefix(recall.notice()) + recall.campaignId() + "/%";
        var rows = recall.senderId() == null ? repository.findMailingWithoutSender(prefix, Limit.of(limit))
                : repository.findMailing(recall.senderId(), prefix, Limit.of(limit));
        if (rows.isEmpty()) {
            return 0;
        }
        var ids = new ArrayList<Long>(rows.size());
        var unread = new ArrayList<Long>();
        for (var row : rows) {
            ids.add((Long) row[0]);
            if (row[2] == null && !Boolean.TRUE.equals(row[3])) {
                unread.add((Long) row[1]);
            }
        }
        counters.removed(UnreadKind.MESSAGE, unread);
        events.publishEvent(new MessagesLeftInboxEvent(ids));
        return repository.deleteByIds(ids);
    }
}
