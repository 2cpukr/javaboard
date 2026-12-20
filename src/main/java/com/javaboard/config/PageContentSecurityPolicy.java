package com.javaboard.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.header.HeaderWriter;

/**
 * Writes the Content-Security-Policy of a page when its response is sent: {@link SecurityConfig#CONTENT_SECURITY_POLICY}
 * (only this site's own scripts and styles), or {@link #AD_PAGE_POLICY} on a site page that marked itself with
 * {@link #allowAds} because it may show a Google AdSense unit. Google's ad script loads further scripts, frames and
 * images from its ad domains and sets inline styles, so those pages allow exactly that, still no inline scripts and no
 * other hosts. Admin pages never allow ads. The Cloudflare Turnstile check page ({@link #allowTurnstile}) may load
 * Cloudflare's script and frame and nothing else. A site page with Google Analytics ({@link #allowAnalytics}) also
 * allows Google's analytics script, beacons and pixels ({@link #withAnalytics}); the Turnstile page never does.
 */
public final class PageContentSecurityPolicy implements HeaderWriter {

    private static final String AD_PAGE = PageContentSecurityPolicy.class.getName() + ".ads";
    private static final String TURNSTILE_PAGE = PageContentSecurityPolicy.class.getName() + ".turnstile";
    private static final String TURNSTILE_HOST = "https://challenges.cloudflare.com";

    /** Cloudflare's Turnstile script, the one external script a page may load (the check page only). */
    public static final String TURNSTILE_SCRIPT = TURNSTILE_HOST + "/turnstile/v0/api.js";

    /** The policy of the Turnstile check page: the strict one plus Cloudflare's challenge script and frame. */
    public static final String TURNSTILE_PAGE_POLICY = "default-src 'self'; script-src 'self' " + TURNSTILE_HOST + "; "
            + "style-src 'self'; img-src 'self' data:; font-src 'self'; connect-src 'self'; frame-src 'self' " + TURNSTILE_HOST
            + "; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";
    private static final String AD_HOSTS = "https://pagead2.googlesyndication.com https://*.googlesyndication.com "
            + "https://*.google.com https://*.gstatic.com https://*.doubleclick.net https://*.adtrafficquality.google";

    /** The policy of pages that may show AdSense units. */
    public static final String AD_PAGE_POLICY = "default-src 'self'; script-src 'self' " + AD_HOSTS + "; "
            + "style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; font-src 'self'; "
            + "connect-src 'self' " + AD_HOSTS + "; frame-src " + AD_HOSTS + " " + SecurityConfig.VIDEO_FRAMES + "; object-src 'none'; base-uri 'self'; "
            + "form-action 'self'; frame-ancestors 'none'";

    /** Google Analytics (GA4) hosts, as Google lists them for a Content-Security-Policy. */
    static final String ANALYTICS_SCRIPT_HOSTS = "https://*.googletagmanager.com";
    static final String ANALYTICS_HOSTS = "https://*.google-analytics.com https://*.analytics.google.com "
            + ANALYTICS_SCRIPT_HOSTS;
    private static final String ANALYTICS_PAGE = PageContentSecurityPolicy.class.getName() + ".analytics";

    /** Marks the current page as one that loads Google Analytics; call before the page is rendered. */
    public static void allowAnalytics(HttpServletRequest request) {
        request.setAttribute(ANALYTICS_PAGE, Boolean.TRUE);
    }

    /** A page policy that also lets Google Analytics load its script and send its beacons and pixels. */
    static String withAnalytics(String policy) {
        return policy.replace("script-src 'self'", "script-src 'self' " + ANALYTICS_SCRIPT_HOSTS)
                .replace("connect-src 'self'", "connect-src 'self' " + ANALYTICS_HOSTS)
                .replace("img-src 'self' data:", "img-src 'self' data: " + ANALYTICS_HOSTS);
    }

    /** Marks the current page as one that may show AdSense units; call before the page is rendered. */
    public static void allowAds(HttpServletRequest request) {
        request.setAttribute(AD_PAGE, Boolean.TRUE);
    }

    /** Whether the current page was marked to show AdSense units ({@link #allowAds}); other pages draw none. */
    public static boolean adsAllowed(HttpServletRequest request) {
        return request.getAttribute(AD_PAGE) != null;
    }

    /** Marks the current page as the Turnstile check page; call before the page is rendered. */
    public static void allowTurnstile(HttpServletRequest request) {
        request.setAttribute(TURNSTILE_PAGE, Boolean.TRUE);
    }

    @Override
    public void writeHeaders(HttpServletRequest request, HttpServletResponse response) {
        if (!response.containsHeader("Content-Security-Policy")) {
            if (request.getAttribute(TURNSTILE_PAGE) != null) {
                response.setHeader("Content-Security-Policy", TURNSTILE_PAGE_POLICY);
                return;
            }
            var policy = request.getAttribute(AD_PAGE) != null ? AD_PAGE_POLICY : SecurityConfig.CONTENT_SECURITY_POLICY;
            response.setHeader("Content-Security-Policy",
                    request.getAttribute(ANALYTICS_PAGE) != null ? withAnalytics(policy) : policy);
        }
    }
}
