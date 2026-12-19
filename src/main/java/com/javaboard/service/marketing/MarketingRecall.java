package com.javaboard.service.marketing;

/**
 * A mailing whose sent notifications or messages are taken back ({@link MarketingSender#recall}): its id and the
 * member account its messages came from ({@code null} for a notification mailing, or when that account was removed).
 */
public record MarketingRecall(Long campaignId, Long senderId) {
}
