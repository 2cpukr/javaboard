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
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Mailings and notices scheduled for the members at a level and above. One being sent now goes to the level it started
 * with, so the highest level waits for it.
 */
@Component
class MailingLevelUsage implements MemberLevelUsage {

    private static final String KEY = "mailing:";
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
        return new Use(KEY + row.id(), MarketingAdminService.MENU,
                "예약된 " + row.kind().label() + " “" + row.title() + "”",
                displayTime.formatMinutes(row.sendAt()) + " · " + row.channel().label(), row.minLevel(), 0);
    }

    @Override
    public List<Moved> move(List<Use> uses, Map<String, Integer> levels) {
        for (var use : uses) {
            if (campaigns.changeScheduledLevel(idOf(use.key()), levels.get(use.key()), Instant.now()) == 0) {
                throw busy(use.label()); // it started meanwhile
            }
        }
        return uses.stream().map(use -> use.movedTo(levels.get(use.key()), null)).toList();
    }

    @Override
    public List<Moved> undoable(List<Moved> moved) {
        var own = moved.stream().filter(one -> one.key().startsWith(KEY)).toList();
        if (own.isEmpty()) {
            return own;
        }
        var waiting = campaigns.findAboveLevel(MarketingAudience.LEVEL, 0, Set.of(MarketingStatus.SCHEDULED)).stream()
                .collect(Collectors.toMap(MarketingCampaignRow::id, MarketingCampaignRow::minLevel));
        return own.stream().filter(one -> Objects.equals(waiting.get(idOf(one.key())), one.to())).toList();
    }

    @Override
    public void undo(List<Moved> moved) {
        // One that started just now goes to the level it started with.
        moved.forEach(one -> campaigns.changeScheduledLevel(idOf(one.key()), one.from(), Instant.now()));
    }

    private static Long idOf(String key) {
        return Long.valueOf(key.substring(KEY.length()));
    }

    private static BusinessException busy(String title) {
        return new BusinessException(HttpStatus.CONFLICT, "highest", BUSY + title);
    }
}
