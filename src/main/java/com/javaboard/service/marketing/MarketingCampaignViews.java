package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.domain.marketing.MarketingStatus;
import com.javaboard.dto.marketing.MarketingViews;
import com.javaboard.repository.marketing.MarketingCampaignRow;
import com.javaboard.service.member.MemberGroupAdminService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Mailings as the marketing admin screens show them. */
@Component
class MarketingCampaignViews {

    private final MarketingSenders senders;
    private final MemberGroupAdminService groups;
    private final DisplayTime displayTime;

    MarketingCampaignViews(MarketingSenders senders, MemberGroupAdminService groups, DisplayTime displayTime) {
        this.senders = senders;
        this.groups = groups;
        this.displayTime = displayTime;
    }

    List<MarketingViews.Campaign> of(List<MarketingCampaignRow> rows) {
        Map<Long, String> groupNames = rows.stream().allMatch(row -> row.groupId() == null) ? Map.of()
                : groups.findAll().stream().collect(Collectors.toMap(group -> group.id(), group -> group.name()));
        return rows.stream().map(row -> view(row, groupNames)).toList();
    }

    /** The share of members reached ("98.5%"), or "-" when it went to nobody. */
    static String successRate(long sent, long failed) {
        return sent + failed == 0 ? "-" : String.format("%.1f%%", sent * 100.0 / (sent + failed));
    }

    private MarketingViews.Campaign view(MarketingCampaignRow row, Map<Long, String> groupNames) {
        String audience = switch (row.audience()) {
            case ALL -> MarketingAudience.ALL.label();
            case LEVEL -> "레벨 " + row.minLevel() + " 이상";
            case GROUP -> "그룹: " + (row.groupId() == null ? "(지운 그룹)" : groupNames.getOrDefault(row.groupId(), "(지운 그룹)"));
        };
        boolean recalling = row.recallRequestedAt() != null && row.recalledAt() == null;
        String recalled = row.expiredNotice() ? "기간 끝나 " + (recalling ? "지우는 중" : "지움") : recalling ? "회수 중" : "회수함";
        return new MarketingViews.Campaign(row.id(), row.kind().name(), row.kind().label(),
                row.expiresAt() == null ? null : displayTime.formatDate(row.expiresAt().minusSeconds(1)),
                row.channel().label(), audience, row.title(), row.status().name(),
                row.status().label(), displayTime.formatMinutes(row.sendAt()), row.sentCount(), row.failedCount(),
                displayTime.format(row.finishedAt()), row.status() == MarketingStatus.SCHEDULED,
                row.status().finished() && !recalling, row.status() == MarketingStatus.SENDING,
                senders.recallable(row.channel())
                        && MarketingCampaign.recallable(row.status(), row.sentCount(), row.recallRequestedAt()),
                row.recallRequestedAt() == null ? null
                        : recalled + " · " + String.format("%,d건", row.recalledCount()),
                successRate(row.sentCount(), row.failedCount()));
    }
}
