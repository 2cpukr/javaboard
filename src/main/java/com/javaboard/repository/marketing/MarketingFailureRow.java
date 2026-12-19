package com.javaboard.repository.marketing;

import com.javaboard.domain.member.MarketingChannel;

import java.time.Instant;

/** A failure with its mailing's title and way, for the failures list. */
public record MarketingFailureRow(Long id, Long campaignId, String title, MarketingChannel channel, Long userId,
                                  String reason, Instant createdAt) {
}
