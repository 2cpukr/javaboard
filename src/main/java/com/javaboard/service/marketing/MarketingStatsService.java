package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.dto.common.DateRange;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.marketing.MarketingViews;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.repository.marketing.MarketingFailureRepository;
import com.javaboard.repository.marketing.MarketingFailureRow;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.editor.RichDocuments;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.ServiceTimeZone;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What became of the mailings, for the admin menu {@value #MENU}: those that ended in a period (at most {@value #MAX_DAYS}
 * days, which is also what is shown at first) with their totals, the members they could not reach, and one mailing.
 */
@Service
public class MarketingStatsService {

    public static final String MENU = "marketing-stats";
    static final int MAX_DAYS = 366;

    private final MarketingCampaignRepository campaigns;
    private final MarketingFailureRepository failures;
    private final MarketingCampaignViews views;
    private final MemberDisplayNames names;
    private final RichDocuments documents;
    private final DisplayTime displayTime;
    private final ServiceTimeZone timeZone;
    private final AdminListSettings listSettings;

    public MarketingStatsService(MarketingCampaignRepository campaigns, MarketingFailureRepository failures,
                                 MarketingCampaignViews views, MemberDisplayNames names, RichDocuments documents,
                                 DisplayTime displayTime, ServiceTimeZone timeZone, AdminListSettings listSettings) {
        this.campaigns = campaigns;
        this.failures = failures;
        this.views = views;
        this.names = names;
        this.documents = documents;
        this.displayTime = displayTime;
        this.timeZone = timeZone;
        this.listSettings = listSettings;
    }

    /** The search as it applies: days put right, no kind for one there is not, the title without the spaces around it. */
    public MarketingViews.Search search(LocalDate from, LocalDate to, String kind, String title) {
        var days = DateRange.of(from, to, LocalDate.now(timeZone.zone()), MAX_DAYS, MAX_DAYS);
        boolean known = MarketingKind.NOTICE.name().equals(kind) || MarketingKind.MARKETING.name().equals(kind);
        return new MarketingViews.Search(days.from(), days.to(), known ? kind : "", title == null ? "" : title.strip());
    }

    @Transactional(readOnly = true)
    public MarketingViews.CampaignPage ended(MarketingViews.Search search, int page) {
        var found = campaigns.findEnded(from(search), until(search), kinds(search), title(search), pageable(page));
        return new MarketingViews.CampaignPage(views.of(found.getContent()), navigation(found), found.getTotalElements());
    }

    /** Over all that {@link #ended} finds, leaving out those that went to nobody (canceled before their time). */
    @Transactional(readOnly = true)
    public MarketingViews.Totals totals(MarketingViews.Search search) {
        var row = campaigns.totals(from(search), until(search), kinds(search), title(search)).getFirst();
        long sent = ((Number) row[1]).longValue();
        long failed = ((Number) row[2]).longValue();
        return new MarketingViews.Totals(((Number) row[0]).longValue(), sent, failed, MarketingCampaignViews.successRate(sent, failed));
    }

    /** The members the mailings {@link #ended} finds could not reach, newest first. */
    @Transactional(readOnly = true)
    public MarketingViews.FailurePage failures(MarketingViews.Search search, int page) {
        return failures(failures.findOfEnded(from(search), until(search), kinds(search), title(search), pageable(page)));
    }

    /** The members one mailing could not reach, newest first. */
    @Transactional(readOnly = true)
    public MarketingViews.FailurePage failures(Long campaignId, int page) {
        return failures(failures.findRows(campaignId, pageable(page)));
    }

    @Transactional(readOnly = true)
    public MarketingViews.Campaign campaign(Long id) {
        return campaigns.findRow(id).map(row -> views.of(List.of(row)).getFirst())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "발송을 찾을 수 없습니다."));
    }

    /** A mailing's body as members see it on its page. */
    @Transactional(readOnly = true)
    public String html(Long id) {
        return campaigns.findById(id).map(campaign -> documents.render(campaign.getContentDoc(), new RenderContext(Map.of())))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "발송을 찾을 수 없습니다."));
    }

    private MarketingViews.FailurePage failures(Page<MarketingFailureRow> found) {
        var members = names.of(found.getContent().stream().map(MarketingFailureRow::userId).distinct().toList());
        var items = found.getContent().stream().map(row -> new MarketingViews.Failure(row.campaignId(), row.title(),
                row.channel().label(), MemberDisplayNames.nameOf(members, row.userId()), row.reason(),
                displayTime.format(row.createdAt()))).toList();
        return new MarketingViews.FailurePage(items, navigation(found), found.getTotalElements());
    }

    private Instant from(MarketingViews.Search search) {
        return displayTime.startOf(search.from());
    }

    private Instant until(MarketingViews.Search search) {
        return displayTime.startOf(search.to().plusDays(1));
    }

    private static List<MarketingKind> kinds(MarketingViews.Search search) {
        return search.kind().isEmpty() ? List.of(MarketingKind.values()) : List.of(MarketingKind.valueOf(search.kind()));
    }

    private static String title(MarketingViews.Search search) {
        return SearchWords.likePattern(search.title().toLowerCase(Locale.ROOT));
    }

    private Pageable pageable(int page) {
        return PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
    }

    private static PageNavigation navigation(Page<?> page) {
        return PageNavigation.of(page.getNumber() + 1, page.getTotalPages());
    }
}
