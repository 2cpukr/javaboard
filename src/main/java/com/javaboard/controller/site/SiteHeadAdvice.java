package com.javaboard.controller.site;

import com.javaboard.config.PageContentSecurityPolicy;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.settings.GeneralSiteSettings;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * What the site pages' head ({@code fragments/head.html}) adds for every {@link SitePage}: the site description
 * ({@code <meta name="description">}) and, when set, Google Analytics on the public pages marked {@link AnalyticsPage},
 * whose hosts the page's policy then allows.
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
        return id.isEmpty() || !publicPage(request) ? null : id;
    }

    /** The page's handler is marked {@link AnalyticsPage} (itself or its controller). */
    private static boolean publicPage(HttpServletRequest request) {
        return request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE) instanceof HandlerMethod handler
                && (handler.hasMethodAnnotation(AnalyticsPage.class)
                || handler.getBeanType().isAnnotationPresent(AnalyticsPage.class));
    }
}
