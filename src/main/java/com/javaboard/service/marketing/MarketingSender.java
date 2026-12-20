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

    /** Whether what this way sent can be taken back (회수): a notification or message can; an email or SMS cannot. */
    default boolean recallable() {
        return false;
    }

    /**
     * Takes back up to {@code limit} of what this way sent for the mailing, in the caller's transaction, lowering the
     * members' unread counts; returns how many it took back (0 when none are left). Called by {@link MarketingRecaller}
     * in batches until it returns 0.
     */
    default int recall(MarketingRecall recall, int limit) {
        return 0;
    }

    /**
     * Sends the two-yearly marketing consent reminder ({@link MarketingConsentReminder}) to the member this way, in the
     * caller's transaction, leading to {@code page}; returns false when this way does not carry the reminder (only
     * notifications and messages do).
     */
    default boolean remindConsent(long userId, MarketingConsentNotice.Text text, String page) {
        return false;
    }
}
