package com.javaboard.security;

import com.javaboard.controller.site.HealthController;
import com.javaboard.service.block.BlockedAddresses;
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
import java.nio.charset.StandardCharsets;

/**
 * Refuses requests from addresses an administrator blocked (/admin/ip-blocks) with 403 and a short page, and those of
 * an address cooling down after too many security failures ({@link SecurityCooldown}) with 429, before any sign-in or
 * page work. The admin area ({@code /admin/**}, {@code /api/admin/**}) is never blocked, so a mistaken rule
 * cannot shut administrators out, nor is {@code /healthz}, which tells an outside watcher of a database in trouble
 * and so must not read the rules from it; the admin sign-in keeps its own attempt limits ({@link LoginAttemptLimiter}).
 */
@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 10)
public class IpBlockFilter extends OncePerRequestFilter {

    private static final String PAGE = """
            <!doctype html><html lang="ko"><head><meta charset="utf-8"><title>접근이 차단되었습니다</title></head>
            <body><h1>접근이 차단되었습니다</h1><p>이 주소에서는 사이트를 이용할 수 없습니다.</p></body></html>
            """;

    private static final String COOLING = """
            <!doctype html><html lang="ko"><head><meta charset="utf-8"><title>잠시 후 다시 시도하세요</title></head>
            <body><h1>잠시 후 다시 시도하세요</h1><p>이 주소에서 요청이 너무 많이 실패했습니다.</p></body></html>
            """;

    private final BlockedAddresses blocked;
    private final SecurityCooldown cooldown;

    public IpBlockFilter(BlockedAddresses blocked, SecurityCooldown cooldown) {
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
            refuse(response, HttpServletResponse.SC_FORBIDDEN, PAGE);
            return;
        }
        var cooling = cooldown.remaining(request.getRemoteAddr());
        if (cooling.isPresent()) {
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, cooling.get().toSeconds())));
            refuse(response, 429, COOLING);
            return;
        }
        chain.doFilter(request, response);
    }

    /** A short page that is never kept by a browser or proxy. */
    static void refuse(HttpServletResponse response, int status, String page) throws IOException {
        response.setStatus(status);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType("text/html;charset=UTF-8");
        response.getOutputStream().write(page.getBytes(StandardCharsets.UTF_8));
    }
}
