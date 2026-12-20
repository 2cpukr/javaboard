package com.javaboard.service.marketing;

/**
 * A mailing whose sent notifications or messages are taken back ({@link MarketingSender#recall}): its id and the
 * member account its messages came from ({@code null} for a notification mailing, a mailing from the site, or when that
 * account was removed), and whether it is a notice (its notifications are of another kind).
 */
public record MarketingRecall(Long campaignId, Long senderId, boolean notice) {
}
