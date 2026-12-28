package com.javaboard.controller.app.site;

import com.javaboard.service.analytics.DailyVisitors;
import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.presence.LiveVisitors;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Counts people using the member app as current visitors and daily visitors, like {@code CurrentVisitorsAdvice} and
 * {@code VisitStatsAdvice} do for site pages.
 * The app says its platform with every request ({@link AppPlatform#HEADER}); other clients of the API do not count.
 * Costs a request no query: the shared count is written at most once a minute per person, the
 * day's rows once a day.
 */
@Component
public class AppVisitorInterceptor implements HandlerInterceptor {

    private final CurrentVisitors currentVisitors;
    private final LiveVisitors liveVisitors;
    private final DailyVisitors dailyVisitors;

    public AppVisitorInterceptor(CurrentVisitors currentVisitors, LiveVisitors liveVisitors,
                                 DailyVisitors dailyVisitors) {
        this.currentVisitors = currentVisitors;
        this.liveVisitors = liveVisitors;
        this.dailyVisitors = dailyVisitors;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        AppPlatform.of(request).ifPresent(platform -> {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            liveVisitors.visitApp(request, authentication, platform);
            currentVisitors.record(request, authentication);
            dailyVisitors.visitApp(request, authentication, platform);
        });
        return true;
    }
}
