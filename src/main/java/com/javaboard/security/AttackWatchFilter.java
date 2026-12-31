package com.javaboard.security;

import com.javaboard.service.attacklog.AttackCounter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Has every site request looked at for signs of an attack ({@link AttackCounter}, "공격 시도") and lets it go on as it
 * would: nothing is refused here. After the IP and User-Agent blocks, whose requests need no more looking at, and before
 * Spring Security, whose firewall answers some of them 400. Not the admin area, where administrators search the records
 * for just such text (its unknown addresses are counted by {@code NotFoundCounter}), nor static files.
 */
@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 7)
public class AttackWatchFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AttackWatchFilter.class);

    private final AttackCounter attacks;

    public AttackWatchFilter(AttackCounter attacks) {
        this.attacks = attacks;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var path = AdminArea.path(request);
        return AdminArea.contains(path) || path.startsWith("/site-ui/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            attacks.look(request);
        } catch (RuntimeException e) {
            log.warn("Could not look at a request for signs of an attack: {}", e.toString());
        }
        chain.doFilter(request, response);
    }
}
