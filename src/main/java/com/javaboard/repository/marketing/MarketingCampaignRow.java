package com.javaboard.repository.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingStatus;
import com.javaboard.domain.member.MarketingChannel;

import java.time.Instant;

/** A marketing mailing in the admin list: everything but its body. */
public record MarketingCampaignRow(Long id, MarketingChannel channel, MarketingAudience audience, Integer minLevel,
                                   Long groupId, String title, MarketingStatus status, Instant sendAt, Integer sentCount,
                                   Integer failedCount, Instant finishedAt, Instant recallRequestedAt,
                                   Instant recalledAt, Integer recalledCount) {
}
