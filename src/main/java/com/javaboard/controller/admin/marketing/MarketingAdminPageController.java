package com.javaboard.controller.admin.marketing;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.marketing.MarketingAdminService;
import com.javaboard.service.marketing.MarketingConsentNotice;
import com.javaboard.service.marketing.MarketingFooter;
import com.javaboard.service.marketing.MarketingQueryService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 마케팅·공지 발송: the mailings (marketing and notices) with the totals and the common footer, the form of a new one, one mailing with its
 * failures, and every failure together.
 */
@AdminMenu(value = MarketingAdminService.MENU, label = "마케팅·공지 발송", group = "회원", order = 38,
        icon = "M10.34 15.84c-.688-.06-1.386-.09-2.09-.09H7.5a4.5 4.5 0 1 1 0-9h.75c.704 0 1.402-.03 2.09-.09m0 9.18c.253.962.584 1.892.985 2.783.247.55.06 1.21-.463 1.511l-.657.38c-.551.318-1.26.117-1.527-.461a20.845 20.845 0 0 1-1.44-4.282m3.102.069a18.03 18.03 0 0 1-.59-4.59c0-1.586.205-3.124.59-4.59m0 9.18a23.848 23.848 0 0 1 8.835 2.535M10.34 6.66a23.847 23.847 0 0 0 8.835-2.535m0 0A23.74 23.74 0 0 0 18.795 3m.38 1.125a23.91 23.91 0 0 1 1.014 5.395m-1.014 8.855c-.118.38-.245.754-.38 1.125m.38-1.125a23.91 23.91 0 0 0 1.014-5.395m0-3.46c.495.413.811 1.035.811 1.73 0 .695-.316 1.317-.811 1.73m0-3.46a24.347 24.347 0 0 1 0 3.46")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MarketingAdminPageController {

    private final MarketingQueryService marketing;
    private final MarketingConsentNotice consentNotice;
    private final MarketingFooter footer;
    private final DisplayTime displayTime;

    public MarketingAdminPageController(MarketingQueryService marketing, MarketingFooter footer,
                                        MarketingConsentNotice consentNotice, DisplayTime displayTime) {
        this.displayTime = displayTime;
        this.consentNotice = consentNotice;
        this.marketing = marketing;
        this.footer = footer;
    }

    @GetMapping(value = "/admin/marketing", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(defaultValue = "1") int page, Model model) {
        model.addAttribute("list", marketing.list(page));
        model.addAttribute("footer", footer.text());
        model.addAttribute("footerMax", MarketingFooter.MAX_LENGTH);
        model.addAttribute("consentAsked", marketing.consentAsked());
        model.addAttribute("noticeSubject", consentNotice.subject());
        model.addAttribute("noticeBody", consentNotice.body());
        model.addAttribute("noticeNotification", NotificationType.MARKETING_CONSENT); // how the preview names it
        model.addAttribute("noticePlaceholders", MarketingConsentNotice.PLACEHOLDERS);
        return "admin/marketing";
    }

    @GetMapping(value = "/admin/marketing/new", produces = MediaType.TEXT_HTML_VALUE)
    public String create(Model model) {
        model.addAttribute("now", displayTime.nowInput());
        model.addAttribute("channels", marketing.channels());
        model.addAttribute("audiences", MarketingAudience.values());
        model.addAttribute("levels", marketing.levelChoices());
        model.addAttribute("groups", marketing.groupChoices());
        model.addAttribute("editor", marketing.editor());
        model.addAttribute("footer", footer.text());
        model.addAttribute("consentAsked", marketing.consentAsked());
        return "admin/marketing-edit";
    }

    @GetMapping(value = "/admin/marketing/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public String campaign(@PathVariable Long id, @RequestParam(defaultValue = "1") int page, Model model) {
        model.addAttribute("campaign", marketing.campaign(id));
        model.addAttribute("html", marketing.html(id));
        model.addAttribute("failures", marketing.failures(id, page));
        model.addAttribute("listUrl", "/admin/marketing/" + id);
        return "admin/marketing-campaign";
    }

    @GetMapping(value = "/admin/marketing/failures", produces = MediaType.TEXT_HTML_VALUE)
    public String failures(@RequestParam(defaultValue = "1") int page, Model model) {
        model.addAttribute("failures", marketing.failures(null, page));
        model.addAttribute("totals", marketing.totals());
        model.addAttribute("listUrl", "/admin/marketing/failures");
        return "admin/marketing-failures";
    }
}
