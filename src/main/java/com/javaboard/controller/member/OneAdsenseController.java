package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.banner.SiteBanners;
import com.javaboard.service.member.OneAdsense;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The row "구글 광고" of 내 정보 ({@link MyInfoPage}): whether the member sees only one AdSense unit on a page (user
 * decision 2026-12-27; every unit until they choose so). Shown while the site has AdSense units. Which one stays is
 * decided in the browser (site-ui/slots.js), which knows what the screen shows. The address says neither "ad" nor
 * "banner", which ad blockers look for.
 */
@SitePage
public class OneAdsenseController {

    private final OneAdsense choice;

    public OneAdsenseController(OneAdsense choice) {
        this.choice = choice;
    }

    @PostMapping("/my/one-unit")
    public String choose(@RequestParam(defaultValue = "false") boolean one,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        choice.choose(principal.getUserId(), one);
        return "redirect:/my/profile?saved#my-account";
    }

    /** Whether the row is there ({@code adsense}); the choice itself comes with {@code siteMember}. */
    @Component
    static class Section implements MyInfoSection {

        private final SiteBanners banners;

        Section(SiteBanners banners) {
            this.banners = banners;
        }

        @Override
        public void show(Long userId, Model model) {
            model.addAttribute("adsense", banners.adSenseShowing());
        }
    }
}
