package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingStatus;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.repository.marketing.MarketingCampaignRow;
import com.javaboard.service.member.level.MemberLevelUsage;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mailings and notices scheduled for the members at a level and above. One being sent now goes to the level it started
 * with, so the highest level waits for it.
 */
@Component
class MailingLevelUsage implements MemberLevelUsage {

    private static final String BUSY = "없어지는 레벨에 보내는 중인 발송이 있습니다. 다 보낸 뒤 다시 낮춰 주세요: ";

    private final MarketingCampaignRepository campaigns;
    private final DisplayTime displayTime;

    MailingLevelUsage(MarketingCampaignRepository campaigns, DisplayTime displayTime) {
        this.campaigns = campaigns;
        this.displayTime = displayTime;
    }

    @Override
    public List<Use> above(int highest) {
        var waiting = campaigns.findAboveLevel(MarketingAudience.LEVEL, highest,
                Set.of(MarketingStatus.SCHEDULED, MarketingStatus.SENDING));
        waiting.stream().filter(row -> row.status() == MarketingStatus.SENDING).findFirst().ifPresent(row -> {
            throw busy(row.title());
        });
        return waiting.stream().map(this::use).toList();
    }

    private Use use(MarketingCampaignRow row) {
        return new Use("mailing:" + row.id(), MarketingAdminService.MENU,
                "예약된 " + row.kind().label() + " “" + row.title() + "”",
                displayTime.formatMinutes(row.sendAt()) + " · " + row.channel().label(), row.minLevel(), 0);
    }

    @Override
    public void move(List<Use> uses, Map<String, Integer> levels) {
        for (var use : uses) {
            long id = Long.parseLong(use.key().substring("mailing:".length()));
            if (campaigns.changeScheduledLevel(id, levels.get(use.key()), Instant.now()) == 0) {
                throw busy(use.label()); // it started meanwhile
            }
        }
    }

    private static BusinessException busy(String title) {
        return new BusinessException(HttpStatus.CONFLICT, "highest", BUSY + title);
    }
}
