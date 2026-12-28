package com.javaboard.controller.site;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.settings.GeneralSiteSettings;
import com.javaboard.service.settings.SiteOwnership;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

/**
 * What the site pages' head ({@code fragments/head.html}) adds for every {@link SitePage}: the site description
 * ({@code <meta name="description">}), on the first page the search engines' ownership tags ({@link SiteOwnership})
 * and, when set, Google Analytics on the public pages marked {@link AnalyticsPage},
 * whose hosts the page's policy then allows.
 */
@ControllerAdvice(annotations = SitePage.class)
public class SiteHeadAdvice {

    private final GeneralSiteSettings general;
    private final SiteAnalytics analytics;
    private final SiteOwnership ownership;

    public SiteHeadAdvice(GeneralSiteSettings general, SiteAnalytics analytics, SiteOwnership ownership) {
        this.general = general;
        this.analytics = analytics;
        this.ownership = ownership;
    }

    @ModelAttribute("siteDescription")
    public String siteDescription() {
        return general.description();
    }

    /** The search engines' ownership tags; they look at the first page only. */
    @ModelAttribute("ownershipMarks")
    public List<SiteOwnership.Mark> ownershipMarks(HttpServletRequest request) {
        return request.getServletPath().equals("/") ? ownership.marks() : List.of();
    }

    /** Google's script for the page head, or {@code null} when analytics is off or the page is not public. */
    @ModelAttribute("analyticsScript")
    public String analyticsScript(HttpServletRequest request) {
        var id = analyticsId(request);
        if (id == null) {
            return null;
        }
        PageContentSecurityPolicy.allowAnalytics(request);
        return SiteAnalytics.scriptUrl(id);
    }

    @ModelAttribute("analyticsId")
    public String analyticsId(HttpServletRequest request) {
        var id = analytics.id();
        return id.isEmpty() || !PublicPages.isPublic(request) ? null : id;
    }
}
