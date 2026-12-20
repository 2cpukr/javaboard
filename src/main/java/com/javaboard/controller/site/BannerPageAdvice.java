package com.javaboard.controller.site;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.service.banner.SiteBanners;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Lets the public site pages ({@link AnalyticsPage}) run Google's ad script while an AdSense banner is being shown
 * anywhere ({@link PageContentSecurityPolicy#AD_PAGE_POLICY}). Every other page keeps the strict policy and shows no
 * AdSense unit ({@code SiteBanners.show}), so Google never gets the address of a password reset, verification or
 * unsubscribe link, a search or a member's own page; the site's own image banners still show everywhere.
 */
@ControllerAdvice(annotations = SitePage.class)
public class BannerPageAdvice {

    private final SiteBanners banners;

    public BannerPageAdvice(SiteBanners banners) {
        this.banners = banners;
    }

    @ModelAttribute
    public void allowAds(HttpServletRequest request) {
        if (PublicPages.isPublic(request) && banners.adSenseShowing()) {
            PageContentSecurityPolicy.allowAds(request);
        }
    }
}
