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
 * Pages a visitor who is not signed in reads again (home, board lists and posts, collections, search, policies) are not sent again
 * when nothing on them changed: the page gets a weak ETag (MD5 of the page, weak so it can still be gzipped) and {@code Cache-Control: private, no-cache}
 * (the browser keeps it but asks every time), and a request whose {@code If-None-Match} matches gets 304 with no body.
 * The page is still made on every request (views are counted, permissions checked); only the transfer is saved.
 * Signed-in members' pages stay {@code no-store} (their pages show their own data). Runs inside the security chain, so
 * it knows who is signed in, and before the security headers are written (they then leave this cache header).
 */
@Configuration(proxyBeanMethods = false)
public class VisitorPageEtags {

    /** The public read pages: home, board lists and posts, members' collections and their posts, site search, policies. */
    static final Pattern PAGES = Pattern.compile("^/((boards|collections)/[^/]+(/\\d+)?|latest|site-collections(/[^/]+)?|search|legal/[^/]+)?$");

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
                    // Weak (W/"..."): Tomcat does not gzip a response that has a strong ETag (it would change the
                    // bytes the tag names), so a strong one left these pages uncompressed (28KB instead of 7KB).
                    var etag = "W/\"" + DigestUtils.md5DigestAsHex(buffered.getContentInputStream()) + "\"";
                    buffered.setHeader(HttpHeaders.ETAG, etag);
                    buffered.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-cache");
                    if (matches(request.getHeader(HttpHeaders.IF_NONE_MATCH), etag)) {
                        buffered.resetBuffer();
                        buffered.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
                    }
                }
            } finally {
                buffered.copyBodyToResponse();
            }
        }

        /** Whether the browser's If-None-Match names this tag (weak comparison: with or without {@code W/}). */
        static boolean matches(String ifNoneMatch, String etag) {
            if (ifNoneMatch == null) {
                return false;
            }
            var tag = etag.substring(2);
            for (var sent : ifNoneMatch.split(",")) {
                var value = sent.trim();
                if (value.equals(etag) || value.equals(tag) || value.equals("*")) {
                    return true;
                }
            }
            return false;
        }
    }
}
