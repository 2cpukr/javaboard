package com.javaboard.repository.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.domain.marketing.MarketingStatus;
import com.javaboard.domain.member.MarketingChannel;

import java.time.Instant;

/** A site mailing in the admin list: everything but its body. */
public record MarketingCampaignRow(Long id, MarketingKind kind, MarketingChannel channel, MarketingAudience audience, Integer minLevel,
                                   Long groupId, String title, MarketingStatus status, Instant sendAt, Integer sentCount,
                                   Integer failedCount, Instant finishedAt, Instant recallRequestedAt,
                                   Instant recalledAt, Integer recalledCount,
                                   Instant expiresAt) {

    /** A notice taken away because its period ended (not an administrator's 회수). */
    public boolean expiredNotice() {
        return expiresAt != null && recallRequestedAt != null && !recallRequestedAt.isBefore(expiresAt);
    }
}
