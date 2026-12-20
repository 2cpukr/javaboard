package com.javaboard.controller.site;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

/** Whether the current page is a public page marked {@link AnalyticsPage}, which may carry Google's scripts. */
public final class PublicPages {

    private PublicPages() {
    }

    /** The page's handler is marked {@link AnalyticsPage} (itself or its controller). */
    public static boolean isPublic(HttpServletRequest request) {
        return request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE) instanceof HandlerMethod handler
                && (handler.hasMethodAnnotation(AnalyticsPage.class)
                || handler.getBeanType().isAnnotationPresent(AnalyticsPage.class));
    }
}
