package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.service.member.MarketingRecipients;
import com.javaboard.service.member.MemberAudience;
import org.springframework.stereotype.Service;

/**
 * How many members a mailing would go to now, for the form to say before it is sent. The same members as
 * {@link MarketingWorker} goes through; who joins, leaves or changes their consent until then is not foreseen.
 */
@Service
public class MailingReach {

    private final MarketingRecipients recipients;
    private final MemberAudience audiences;

    public MailingReach(MarketingRecipients recipients, MemberAudience audiences) {
        this.recipients = recipients;
        this.audiences = audiences;
    }

    /** {@code minLevel} counts only for LEVEL and {@code groupId} only for GROUP; without its level or group, nobody. */
    public long count(MarketingKind kind, MarketingChannel channel, MarketingAudience audience, Integer minLevel, Long groupId) {
        var level = audience == MarketingAudience.LEVEL ? minLevel : null;
        var group = audience == MarketingAudience.GROUP ? groupId : null;
        if (audience != MarketingAudience.ALL && level == null && group == null) {
            return 0;
        }
        return kind == MarketingKind.NOTICE ? audiences.count(level, group) : recipients.count(channel, level, group);
    }
}
