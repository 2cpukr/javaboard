package com.javaboard.security;

import com.javaboard.controller.site.HealthController;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.block.BlockedAddresses;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.ratelimit.RequestSender;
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

/**
 * Refuses requests from addresses an administrator blocked (/admin/ip-blocks) with 403 and a short page ({@link RefusalPage}), and those of
 * an address cooling down after too many security failures ({@link SecurityCooldown}) with 429, before any sign-in or
 * page work. The admin area ({@code /admin/**}, {@code /api/admin/**}) is never blocked, so a mistaken rule
 * cannot shut administrators out, nor is {@code /healthz}, which tells an outside watcher of a database in trouble
 * and so must not read the rules from it; the admin sign-in keeps its own attempt limits ({@link LoginAttemptLimiter}).
 */
@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 10)
public class IpBlockFilter extends OncePerRequestFilter {

    private final BlockedAddresses blocked;
    private final SecurityCooldown cooldown;
    private final RateLimitRecorder recorder;

    public IpBlockFilter(BlockedAddresses blocked, SecurityCooldown cooldown, RateLimitRecorder recorder) {
        this.recorder = recorder;
        this.blocked = blocked;
        this.cooldown = cooldown;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var path = AdminArea.path(request);
        return AdminArea.contains(path) || path.equals(HealthController.PATH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (blocked.isBlocked(request.getRemoteAddr())) {
            RefusalPage.BLOCKED.send(response);
            return;
        }
        var cooling = cooldown.remaining(request.getRemoteAddr());
        if (cooling.isPresent()) {
            recorder.refused(RateLimitArea.SECURITY_LOG, request.getRemoteAddr(), null, RequestSender.of(request));
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, cooling.get().toSeconds())));
            RefusalPage.TOO_MANY.send(response);
            return;
        }
        chain.doFilter(request, response);
    }
}
