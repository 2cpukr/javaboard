package com.javaboard.controller.site;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.settings.GeneralSiteSettings;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * What the site pages' head ({@code fragments/head.html}) adds for every {@link SitePage}: the site description
 * ({@code <meta name="description">}) and, when set, Google Analytics, whose hosts the page's policy then allows.
 */
@ControllerAdvice(annotations = SitePage.class)
public class SiteHeadAdvice {

    private final GeneralSiteSettings general;
    private final SiteAnalytics analytics;

    public SiteHeadAdvice(GeneralSiteSettings general, SiteAnalytics analytics) {
        this.general = general;
        this.analytics = analytics;
    }

    @ModelAttribute("siteDescription")
    public String siteDescription() {
        return general.description();
    }

    /** Google's script for the page head, or {@code null} when analytics is off. */
    @ModelAttribute("analyticsScript")
    public String analyticsScript(HttpServletRequest request) {
        var id = analytics.id();
        if (id.isEmpty()) {
            return null;
        }
        PageContentSecurityPolicy.allowAnalytics(request);
        return SiteAnalytics.scriptUrl(id);
    }

    @ModelAttribute("analyticsId")
    public String analyticsId() {
        var id = analytics.id();
        return id.isEmpty() ? null : id;
    }
}
