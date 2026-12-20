package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.marketing.MarketingConsentReminder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The two-yearly reminder of the marketing consent as the member reads it now (where its notification leads), with a
 * link to change the consent; when the member no longer agrees, says so instead.
 */
@SitePage
public class MyMarketingNoticeController {

    private final MarketingConsentReminder reminder;

    public MyMarketingNoticeController(MarketingConsentReminder reminder) {
        this.reminder = reminder;
    }

    @GetMapping(MarketingConsentReminder.PAGE)
    public String notice(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        model.addAttribute("notice", reminder.text(principal.getUserId()).orElse(null));
        return "my/marketing-notice";
    }
}
