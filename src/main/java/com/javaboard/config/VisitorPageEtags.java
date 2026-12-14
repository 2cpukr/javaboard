package com.javaboard.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.DigestUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * Pages a visitor who is not signed in reads again (home, board lists and posts, search, policies) are not sent again
 * when nothing on them changed: the page gets an ETag (MD5 of the page) and {@code Cache-Control: private, no-cache}
 * (the browser keeps it but asks every time), and a request whose {@code If-None-Match} matches gets 304 with no body.
 * The page is still made on every request (views are counted, permissions checked); only the transfer is saved.
 * Signed-in members' pages stay {@code no-store} (their pages show their own data). Runs inside the security chain, so
 * it knows who is signed in, and before the security headers are written (they then leave this cache header).
 */
@Configuration(proxyBeanMethods = false)
public class VisitorPageEtags {

    /** The public read pages: home, board lists and posts, site search, policies. */
    static final Pattern PAGES = Pattern.compile("^/(boards/[^/]+(/\\d+)?|search|policies/[^/]+)?$");

    @Bean
    FilterRegistrationBean<Filter> visitorPageEtagFilter() {
        var registration = new FilterRegistrationBean<>(new Filter());
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        registration.addUrlPatterns("/*");
        return registration;
    }

    static final class Filter extends OncePerRequestFilter {

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            return !"GET".equals(request.getMethod())
                    || !PAGES.matcher(request.getRequestURI().substring(request.getContextPath().length())).matches();
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            var signedIn = SecurityContextHolder.getContext().getAuthentication();
            if (signedIn != null && !(signedIn instanceof AnonymousAuthenticationToken) && signedIn.isAuthenticated()) {
                chain.doFilter(request, response);
                return;
            }
            var buffered = new ContentCachingResponseWrapper(response);
            try {
                chain.doFilter(request, buffered);
                var type = buffered.getContentType();
                if (buffered.getStatus() == HttpServletResponse.SC_OK && type != null && type.startsWith("text/html")
                        && !buffered.containsHeader(HttpHeaders.CACHE_CONTROL)) {
                    var etag = "\"" + DigestUtils.md5DigestAsHex(buffered.getContentInputStream()) + "\"";
                    buffered.setHeader(HttpHeaders.ETAG, etag);
                    buffered.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-cache");
                    if (etag.equals(request.getHeader(HttpHeaders.IF_NONE_MATCH))) {
                        buffered.resetBuffer();
                        buffered.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
                    }
                }
            } finally {
                buffered.copyBodyToResponse();
            }
        }
    }
}
