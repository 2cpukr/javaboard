package com.javaboard.service.marketing;

/**
 * One mailing to one member: who it comes from ({@code senderId}, the member account a message is sent from, or
 * {@code null}), its title, its text with the common footer, and the address of its own page (the formatted body and the
 * unsubscribe button, opened without signing in), and whether it is a notice (공지: no unsubscribe, sent whatever the
 * member chose).
 */
public record MarketingDelivery(long campaignId, long userId, Long senderId, String title, String text, String pageUrl,
                                boolean notice) {
}
