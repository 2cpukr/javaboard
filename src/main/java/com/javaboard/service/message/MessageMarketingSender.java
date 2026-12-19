package com.javaboard.service.message;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.service.marketing.MarketingDelivery;
import com.javaboard.service.marketing.MarketingRefusal;
import com.javaboard.service.marketing.MarketingSender;
import org.springframework.stereotype.Component;

/** Marketing by message: the mailing's text (body and footer) from the member account the administrator chose. */
@Component
class MessageMarketingSender implements MarketingSender {

    private final MessageService messages;

    MessageMarketingSender(MessageService messages) {
        this.messages = messages;
    }

    @Override
    public MarketingChannel channel() {
        return MarketingChannel.MESSAGE;
    }

    @Override
    public void send(MarketingDelivery delivery) {
        if (delivery.senderId() == null) {
            throw new MarketingRefusal("보내는 회원 계정이 없음");
        }
        if (!messages.sendMailing(delivery.senderId(), delivery.userId(), delivery.title(), delivery.text(),
                delivery.pageUrl())) {
            throw new MarketingRefusal("보내는 회원과 차단 관계");
        }
    }
}
