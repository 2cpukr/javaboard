package com.javaboard.security.turnstile;

import com.javaboard.controller.site.SitePage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.EnumSet;
import java.util.Set;

/**
 * Sends a request to the Turnstile check when it is one of the chosen places and its IP and browser have no pass:
 * {@link TurnstilePlace#SITE} is a GET of any {@link SitePage} page (search engines on the exempt list go through),
 * chosen or for now, because the site is busy ({@link TurnstileGate#checksFirstVisit}); the others match their own pages and form posts. A strict place among them needs a real pass.
 */
class TurnstileInterceptor implements HandlerInterceptor {

    private final TurnstileGate gate;
    private final TurnstileSettings settings;

    TurnstileInterceptor(TurnstileGate gate, TurnstileSettings settings) {
        this.gate = gate;
        this.settings = settings;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!gate.active()) {
            return true;
        }
        var places = placesOf(request, handler);
        boolean strict = gate.strict(places);
        if (places.isEmpty() || gate.passed(request, strict)) {
            return true;
        }
        response.sendRedirect(request.getContextPath()
                + TurnstileGate.challengeUrl(TurnstileGate.returnPath(request), strict));
        return false;
    }

    /** The places to check this request belongs to. */
    private Set<TurnstilePlace> placesOf(HttpServletRequest request, Object handler) {
        var chosen = settings.places();
        var found = EnumSet.noneOf(TurnstilePlace.class);
        for (var place : chosen) {
            if (place.matches(request)) {
                found.add(place);
            }
        }
        if ("GET".equals(request.getMethod())
                && handler instanceof HandlerMethod method && method.getBeanType().isAnnotationPresent(SitePage.class)
                && !settings.exempt(request.getHeader(HttpHeaders.USER_AGENT))
                && gate.checksFirstVisit(request)) {
            found.add(TurnstilePlace.SITE);
        }
        return found;
    }
}
