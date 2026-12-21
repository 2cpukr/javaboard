package com.javaboard.controller.site;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Every site page tells the browser which links it may fetch before the click ({@link PrefetchRules}). */
@ControllerAdvice(annotations = SitePage.class)
public class PrefetchAdvice {

    private final PrefetchRules rules;

    public PrefetchAdvice(PrefetchRules rules) {
        this.rules = rules;
    }

    @ModelAttribute
    public void prefetchRules(HttpServletRequest request, HttpServletResponse response) {
        if ("GET".equals(request.getMethod())) {
            rules.header(request).ifPresent(header -> response.setHeader("Speculation-Rules", header));
        }
    }
}
