package com.javaboard.service.member;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.repository.member.UserConsentRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Who may receive marketing information by a given way: ACTIVE members who agreed to the marketing consent and
 * chose that way on My page ({@link MarketingChannels}). For senders (e.g. an admin marketing mailing), which page
 * through the ids with {@link #activeMemberIds}. Whether a member can actually be reached that way (an email
 * address, a phone number, a push token) is the sender's check: javaboard takes no phone numbers.
 */
@Service
public class MarketingRecipients {

    /** Most ids one call returns. */
    public static final int MAX_PAGE_SIZE = 1000;

    private final UserConsentRepository consents;

    public MarketingRecipients(UserConsentRepository consents) {
        this.consents = consents;
    }

    /**
     * Ids, in ascending order, of ACTIVE members who receive marketing by {@code channel}, after {@code afterId}
     * (start with 0, then pass the last id returned; an empty list means the end). {@code size} is capped at
     * {@link #MAX_PAGE_SIZE}.
     */
    @Transactional(readOnly = true)
    public List<Long> activeMemberIds(MarketingChannel channel, long afterId, int size) {
        int limit = Math.clamp(size, 1, MAX_PAGE_SIZE);
        return consents.findMarketingRecipientIds(channel.consentType(), MemberStatus.ACTIVE, afterId,
                PageRequest.of(0, limit));
    }

    /** How many {@link #activeMemberIds} finds, narrowed to {@code level} and up or to a group (null: not narrowed). */
    @Transactional(readOnly = true)
    public long count(MarketingChannel channel, Integer level, Long groupId) {
        return consents.countMarketingRecipients(channel.consentType(), MemberStatus.ACTIVE, level == null ? 0 : level,
                groupId == null ? 0 : groupId);
    }

    /** Whether the member is ACTIVE and receives marketing by {@code channel}. */
    @Transactional(readOnly = true)
    public boolean receives(long userId, MarketingChannel channel) {
        return activeMemberIds(channel, userId - 1, 1).contains(userId);
    }
}
