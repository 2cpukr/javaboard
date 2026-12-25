package com.javaboard.controller.site;

import com.javaboard.service.analytics.DailyVisitors;
import com.javaboard.service.visitor.PreviewRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Counts each site page request toward the daily visitors, and gives the pages today's and this month's numbers
 * ({@code siteVisits}) when administrators show them in the sidebar ({@code null} otherwise).
 */
@ControllerAdvice(annotations = SitePage.class)
public class VisitStatsAdvice {

    private final DailyVisitors dailyVisitors;

    public VisitStatsAdvice(DailyVisitors dailyVisitors) {
        this.dailyVisitors = dailyVisitors;
    }

    @ModelAttribute("siteVisits")
    public DailyVisitors.SidebarCounts siteVisits(HttpServletRequest request, Authentication authentication) {
        if (!PreviewRequest.is(request)) {
            dailyVisitors.visit(request, authentication);
        }
        return dailyVisitors.sidebarCounts().orElse(null);
    }
}
