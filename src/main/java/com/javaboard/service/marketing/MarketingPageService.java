package com.javaboard.service.marketing;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.editor.RichDocuments;
import com.javaboard.service.member.MemberConsentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * A mailing's own page for one member ({@link MarketingLinks}), opened without signing in: the formatted body, the
 * common footer and an unsubscribe button that stops marketing by that mailing's way for that member (audited on the
 * member, {@code MEMBER_CONSENT_UPDATE}). Nothing about the member is shown. A token the mailing never made is refused
 * (404) and written to the security log ({@code MARKETING_LINK_REFUSED}, without the token), where administrators see
 * every attempt together.
 */
@Service
public class MarketingPageService {

    /** What the page shows. */
    public record Page(String title, String html, String footer, String channel) {
    }

    private final MarketingCampaignRepository campaigns;
    private final RichDocuments documents;
    private final MarketingFooter footer;
    private final MemberConsentService consents;
    private final SecurityFailureAuditor audit;

    public MarketingPageService(MarketingCampaignRepository campaigns, RichDocuments documents, MarketingFooter footer,
                                MemberConsentService consents, SecurityFailureAuditor audit) {
        this.campaigns = campaigns;
        this.documents = documents;
        this.footer = footer;
        this.consents = consents;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page page(Long id, String token, String ip, String userAgent) {
        var campaign = check(id, token, ip, userAgent).campaign();
        return new Page(campaign.getTitle(), documents.render(campaign.getContentDoc(), new RenderContext(Map.of())),
                footer.text(), campaign.getChannel().label());
    }

    /** Refuses the mailing's way for the member the token names; returns the way's name ("쪽지"). */
    @Transactional
    public String unsubscribe(Long id, String token, String ip, String userAgent) {
        var checked = check(id, token, ip, userAgent);
        consents.refuseMarketing(checked.userId(), checked.campaign().getChannel());
        return checked.campaign().getChannel().label();
    }

    private record Checked(MarketingCampaign campaign, long userId) {
    }

    private Checked check(Long id, String token, String ip, String userAgent) {
        var campaign = campaigns.findById(id).orElse(null);
        var userId = campaign == null ? null : MarketingLinks.member(campaign, token).orElse(null);
        if (userId == null) {
            audit.recordFailure(AuditAction.MARKETING_LINK_REFUSED, MarketingLinks.PREFIX + id,
                    campaign == null ? "mailing=none" : "token=invalid", ip, userAgent);
            throw new BusinessException(HttpStatus.NOT_FOUND, "없는 주소이거나 지워진 발송입니다.");
        }
        return new Checked(campaign, userId);
    }
}
