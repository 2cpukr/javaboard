package com.javaboard.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;

import java.io.IOException;

/**
 * Content-hashed static file links (Thymeleaf {@code @{...}} → {@code /site-ui/site-<md5>.css}) without the cost on
 * every other link. Spring's {@link ResourceUrlEncodingFilter} asks the resource handlers about each link a page
 * builds; the catch-all static handler ({@code /**}) then looks for a file of that name in every static folder of the
 * jar, and a missing file is never remembered. A board list has dozens of post links, so the load test spent two thirds
 * of the server's CPU looking for {@code static/boards/free/123}. Here only links whose last part has a file extension
 * are looked up; the others are encoded as without the filter. This bean takes the place of Spring Boot's filter.
 */
@Configuration(proxyBeanMethods = false)
public class StaticAssetLinks {

    @Bean
    FilterRegistrationBean<ResourceUrlEncodingFilter> resourceUrlEncodingFilter() {
        var registration = new FilterRegistrationBean<ResourceUrlEncodingFilter>(new FileLinksOnly());
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        return registration;
    }

    /** True for a link to a file: its last path part, before any query or fragment, has an extension. */
    static boolean isFileLink(String url) {
        int end = url.length();
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        int slash = url.lastIndexOf('/', end - 1);
        int dot = url.lastIndexOf('.', end - 1);
        return dot > slash && dot < end - 1;
    }

    static final class FileLinksOnly extends ResourceUrlEncodingFilter {

        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (!(response instanceof HttpServletResponse original)) {
                super.doFilter(request, response, chain);
                return;
            }
            super.doFilter(request, response, (encodingRequest, encodingResponse) ->
                    chain.doFilter(encodingRequest, new PageLinksAsIs((HttpServletResponse) encodingResponse, original)));
        }
    }

    /** Sends file links to the resource lookup and every other link straight to the response beneath it. */
    private static final class PageLinksAsIs extends HttpServletResponseWrapper {

        private final HttpServletResponse original;

        PageLinksAsIs(HttpServletResponse encoding, HttpServletResponse original) {
            super(encoding);
            this.original = original;
        }

        @Override
        public String encodeURL(String url) {
            return isFileLink(url) ? super.encodeURL(url) : original.encodeURL(url);
        }
    }
}
