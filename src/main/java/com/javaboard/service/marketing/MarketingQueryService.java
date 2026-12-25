package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.domain.marketing.MarketingStatus;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.dto.marketing.MarketingViews;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.repository.marketing.MarketingCampaignRow;
import com.javaboard.repository.marketing.MarketingFailureRepository;
import com.javaboard.repository.marketing.MarketingFailureRow;
import com.javaboard.service.editor.EditorFeatures;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.editor.RichDocuments;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberGroupAdminService;
import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The marketing admin screens: the list with the totals, one mailing with its failures, every failure, and the form. */
@Service
public class MarketingQueryService {

    /** Editor features a mailing cannot use: images are kept by the post or popup they belong to. */
    private static final List<String> LEFT_OUT = List.of("image");

    private final MarketingCampaignRepository campaigns;
    private final MarketingFailureRepository failures;
    private final MarketingSenders senders;
    private final MemberLevels levels;
    private final MemberGroupAdminService groups;
    private final MemberDisplayNames names;
    private final EditorFeatures features;
    private final RichDocuments documents;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;

    public MarketingQueryService(MarketingCampaignRepository campaigns, MarketingFailureRepository failures,
                                 MarketingSenders senders, MemberLevels levels, MemberGroupAdminService groups,
                                 MemberDisplayNames names, EditorFeatures features, RichDocuments documents,
                                 DisplayTime displayTime, AdminListSettings listSettings) {
        this.campaigns = campaigns;
        this.failures = failures;
        this.senders = senders;
        this.levels = levels;
        this.groups = groups;
        this.names = names;
        this.features = features;
        this.documents = documents;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    @Transactional(readOnly = true)
    public MarketingViews.CampaignPage list(int page) {
        var result = campaigns.findRows(PageRequest.of(PageNavigation.index(page), listSettings.pageSize()));
        var groupNames = groupNames();
        var items = result.getContent().stream().map(row -> view(row, groupNames)).toList();
        return new MarketingViews.CampaignPage(items, navigation(result), totals());
    }

    @Transactional(readOnly = true)
    public MarketingViews.Totals totals() {
        var row = campaigns.totals().getFirst();
        long count = ((Number) row[0]).longValue();
        long sent = ((Number) row[1]).longValue();
        long failed = ((Number) row[2]).longValue();
        String rate = sent + failed == 0 ? "-"
                : String.format("%.1f%%", sent * 100.0 / (sent + failed));
        return new MarketingViews.Totals(count, sent, failed, rate);
    }

    @Transactional(readOnly = true)
    public MarketingViews.Campaign campaign(Long id) {
        return campaigns.findRow(id).map(row -> view(row, groupNames()))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "발송을 찾을 수 없습니다."));
    }

    /** A mailing's body as members see it on its page. */
    @Transactional(readOnly = true)
    public String html(Long id) {
        return campaigns.findById(id).map(campaign -> documents.render(campaign.getContentDoc(), new RenderContext(Map.of())))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "발송을 찾을 수 없습니다."));
    }

    /** Failures of one mailing, or of every mailing when {@code campaignId} is null, newest first. */
    @Transactional(readOnly = true)
    public MarketingViews.FailurePage failures(Long campaignId, int page) {
        var pageable = PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
        var result = campaignId == null ? failures.findRows(pageable) : failures.findRows(campaignId, pageable);
        var members = names.of(result.getContent().stream().map(MarketingFailureRow::userId).distinct().toList());
        var items = result.getContent().stream().map(row -> new MarketingViews.Failure(row.campaignId(), row.title(),
                row.channel().label(), MemberDisplayNames.nameOf(members, row.userId()), row.reason(),
                displayTime.format(row.createdAt()))).toList();
        return new MarketingViews.FailurePage(items, navigation(result), result.getTotalElements());
    }

    public List<MarketingViews.Choice> kinds() {
        return Arrays.stream(MarketingKind.values()).map(kind -> new MarketingViews.Choice(kind.name(), kind.label())).toList();
    }

    public List<MarketingViews.Channel> channels() {
        return Arrays.stream(MarketingChannel.values())
                .map(channel -> new MarketingViews.Channel(channel.name(), channel.label(), senders.ready(channel))).toList();
    }

    @Transactional(readOnly = true)
    public List<MarketingViews.Choice> levelChoices() {
        return levels.all().stream().filter(level -> level.level() > MemberLevels.VISITOR).map(level -> new MarketingViews.Choice(String.valueOf(level.level()),
                level.level() + " " + level.name())).toList();
    }

    @Transactional(readOnly = true)
    public List<MarketingViews.Choice> groupChoices() {
        return groups.findAll().stream().filter(group -> group.active())
                .map(group -> new MarketingViews.Choice(String.valueOf(group.id()), group.name())).toList();
    }

    /** Whether the site asks for marketing consent now (off: nothing can be sent). */
    public boolean consentAsked() {
        return senders.consentAsked();
    }

    /** The web editor of the form: the features allowed now, without images. */
    public EditorFormView editor() {
        var form = features.form(RichDocuments.fromText(""), "/admin/marketing", 0);
        return new EditorFormView(true, form.doc(), form.features().stream().filter(key -> !LEFT_OUT.contains(key)).toList(),
                form.colors(), form.uploadUrl(), form.imageUrl(), 0, form.imageMaxSize(), false);
    }

    private Map<Long, String> groupNames() {
        return groups.findAll().stream().collect(Collectors.toMap(group -> group.id(), group -> group.name()));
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
                        : recalled + " · " + row.recalledCount() + "건");
    }

    private static PageNavigation navigation(Page<?> page) {
        return PageNavigation.of(page.getNumber() + 1, page.getTotalPages());
    }
}
