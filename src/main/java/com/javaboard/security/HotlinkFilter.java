package com.javaboard.security;

import com.javaboard.service.block.HotlinkRules;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;

/**
 * Keeps other sites from showing this site's images on their pages (hotlinking) while {@link HotlinkRules} says so,
 * for every image the site serves (uploaded pictures, banners, icons, static files): an image request a browser makes
 * for another site's page gets 403 with an empty body, before any sign-in or file work, so the site does not pay for
 * the traffic. A browser says so itself: {@code Sec-Fetch-Dest: image} with {@code Sec-Fetch-Site: cross-site}
 * (same-site subdomains are fine); for a browser without these headers, an {@code Accept: image/...} request whose
 * {@code Referer} is another host. The Referer is never required, so a missing one (privacy settings) is never
 * blocked. Image requests from the site's own pages also get {@code Cross-Origin-Resource-Policy: same-site}, so a
 * browser will not draw them on another site even from a copy it kept (left out while other sites are allowed).
 * Not touched: opening an image address directly, link preview robots (KakaoTalk etc.) and the app, which send
 * none of these.
 */
@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 8)
public class HotlinkFilter extends OncePerRequestFilter {

    static final String SEC_FETCH_SITE = "Sec-Fetch-Site";
    static final String SEC_FETCH_DEST = "Sec-Fetch-Dest";
    static final String CORP = "Cross-Origin-Resource-Policy";
    private static final Logger log = LoggerFactory.getLogger(HotlinkFilter.class);

    private final HotlinkRules rules;

    public HotlinkFilter(HotlinkRules rules) {
        this.rules = rules;
    }

    /** Only image requests are looked at (cheap header checks first, no setting read for pages and scripts). */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String dest = request.getHeader(SEC_FETCH_DEST);
        if (dest != null) {
            return !"image".equals(dest);
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept == null || !accept.startsWith("image/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean enabled;
        try {
            enabled = rules.enabled();
        } catch (RuntimeException e) {
            log.warn("Could not read the hotlink setting, not blocking: {}", e.toString());
            enabled = false;
        }
        if (enabled && fromAnotherSite(request) && !rules.allows(refererHost(request))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setContentLength(0);
            return;
        }
        if (enabled && rules.allowedHosts().isEmpty()) {
            response.setHeader(CORP, "same-site");
        }
        chain.doFilter(request, response);
    }

    private static boolean fromAnotherSite(HttpServletRequest request) {
        String site = request.getHeader(SEC_FETCH_SITE);
        if (site != null) {
            return "cross-site".equals(site);
        }
        String referer = refererHost(request);
        return referer != null && !sameSite(referer, request.getServerName());
    }

    private static String refererHost(HttpServletRequest request) {
        String referer = request.getHeader(HttpHeaders.REFERER);
        if (referer == null || referer.isBlank()) {
            return null;
        }
        try {
            String host = URI.create(referer.strip()).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The same host, or one under the other (www.example.com and example.com). */
    private static boolean sameSite(String a, String b) {
        if (b == null) {
            return true;
        }
        String other = b.toLowerCase(Locale.ROOT);
        return a.equals(other) || a.endsWith("." + other) || other.endsWith("." + a);
    }
}
