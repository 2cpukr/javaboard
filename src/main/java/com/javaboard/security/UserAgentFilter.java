package com.javaboard.security;

import com.javaboard.controller.banner.AdsTxtController;
import com.javaboard.controller.site.HealthController;
import com.javaboard.service.analytics.UserAgentAddressCounter;
import com.javaboard.service.analytics.UserAgentCounter;
import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.block.BlockedAgentCounts;
import com.javaboard.service.block.UserAgentRules;
import com.javaboard.security.social.disconnect.SocialDisconnects;
import com.javaboard.service.mail.bounce.MailBounces;
import com.javaboard.service.visitor.PreviewRequest;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Refuses requests whose User-Agent an administrator blocked (/admin/bot-block, {@link UserAgentRules}) with 403 and an
 * empty body, before any sign-in or page work, right after {@link IpBlockFilter}; and counts site requests per
 * User-Agent for the statistics ({@link UserAgentCounter}, with their addresses: {@link UserAgentAddressCounter};
 * static files are not counted). {@code /robots.txt} is never blocked, so crawlers can always read what they may visit, nor {@code /ads.txt} and {@code /app-ads.txt} (advertising systems), nor {@code /healthz} (uptime watchers, not counted). What mail services and SNSs report ({@link MailBounces}, {@link SocialDisconnects}) proves itself and is no visit: neither blocked nor counted. The admin area is neither blocked nor counted, like
 * {@link IpBlockFilter}.
 */
@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 9)
public class UserAgentFilter extends OncePerRequestFilter {

    /** Read by robots of every name; a rule must not hide them, nor stop the uptime watchers. */
    private static final Set<String> NEVER_BLOCKED = Set.of("/robots.txt", AdsTxtController.PATH,
            AdsTxtController.APP_PATH, HealthController.PATH);
    private static final List<String> NOT_COUNTED = List.of("/site-ui/", BannerImageStore.URL_PREFIX,
            "/level-icons/", "/site-icons/",
            "/favicon.ico", "/error", HealthController.PATH);

    private final UserAgentRules rules;
    private final BlockedAgentCounts blockedCounts;
    private final UserAgentCounter counter;
    private final UserAgentAddressCounter addresses;

    public UserAgentFilter(UserAgentRules rules, BlockedAgentCounts blockedCounts, UserAgentCounter counter,
                           UserAgentAddressCounter addresses) {
        this.rules = rules;
        this.blockedCounts = blockedCounts;
        this.counter = counter;
        this.addresses = addresses;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var path = AdminArea.path(request);
        return AdminArea.contains(path) || path.startsWith(MailBounces.PATH) || path.startsWith(SocialDisconnects.PATH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var path = AdminArea.path(request);
        var userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        var rule = NEVER_BLOCKED.contains(path) ? Optional.<String>empty() : rules.match(userAgent);
        if (!PreviewRequest.is(request) && NOT_COUNTED.stream().noneMatch(path::startsWith)) {
            counter.count(userAgent, rule.isPresent());
            addresses.count(userAgent, request.getRemoteAddr(), rule.isPresent());
        }
        if (rule.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        blockedCounts.record(rule.get());
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentLength(0);
    }
}
