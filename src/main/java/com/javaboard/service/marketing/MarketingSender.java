package com.javaboard.service.marketing;

import com.javaboard.domain.member.MarketingChannel;

/**
 * Sends a marketing mailing to one member by one way. javaboard has senders for notifications and messages; a way
 * without a sender bean (email and SMS for now) shows as "준비 중" and cannot be chosen, so a site adds one by adding
 * a bean (e.g. an SMS sender in its own repository).
 */
public interface MarketingSender {

    MarketingChannel channel();

    /**
     * Sends to {@code delivery.userId()} in the caller's transaction; throws {@link MarketingRefusal} when the member
     * cannot be reached this way (no address, blocked the sender, ...).
     */
    void send(MarketingDelivery delivery);
}
