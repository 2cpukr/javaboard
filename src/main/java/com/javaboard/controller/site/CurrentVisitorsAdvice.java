package com.javaboard.controller.site;

import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.presence.LiveVisitors;
import com.javaboard.service.visitor.PreviewRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Counts each site page request as a current visitor and gives the pages the count ({@code currentVisitors}, shown
 * in the sidebar). Admin pages and APIs are not site pages, so they neither count nor show it.
 */
@ControllerAdvice(annotations = SitePage.class)
public class CurrentVisitorsAdvice {

    private final CurrentVisitors currentVisitors;
    private final LiveVisitors liveVisitors;

    public CurrentVisitorsAdvice(CurrentVisitors currentVisitors, LiveVisitors liveVisitors) {
        this.liveVisitors = liveVisitors;
        this.currentVisitors = currentVisitors;
    }

    @ModelAttribute("currentVisitors")
    public long currentVisitors(HttpServletRequest request, Authentication authentication) {
        if (PreviewRequest.is(request)) {
            return currentVisitors.current();
        }
        liveVisitors.visit(request, authentication);
        return currentVisitors.visit(request, authentication);
    }
}
