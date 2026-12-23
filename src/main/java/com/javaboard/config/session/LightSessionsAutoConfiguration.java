package com.javaboard.config.session;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Puts {@link LightSessions} between Spring Session and its JDBC store. An auto-configuration, because Spring Boot makes
 * the JDBC store only when the application has no session store of its own by then
 * ({@code META-INF/spring/...AutoConfiguration.imports}).
 */
@AutoConfiguration(after = JdbcSessionAutoConfiguration.class)
@ConditionalOnBean(JdbcIndexedSessionRepository.class)
public class LightSessionsAutoConfiguration {

    @Bean
    @Primary
    LightSessions<? extends Session> lightSessions(JdbcIndexedSessionRepository store) {
        return over(store);
    }

    // Generic, as the store's own session class is not public.
    private static <S extends Session> LightSessions<S> over(FindByIndexNameSessionRepository<S> store) {
        return new LightSessions<>(store);
    }

    /** Around Spring Session's own filter, so both times it saves are within the request. */
    @Bean
    FilterRegistrationBean<OncePerRequestFilter> lightSessionsRequest(LightSessions<? extends Session> sessions) {
        var registration = new FilterRegistrationBean<OncePerRequestFilter>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                sessions.<ServletException, IOException>during(() -> chain.doFilter(request, response));
            }
        });
        registration.setName("lightSessionsRequest");
        registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER - 1);
        return registration;
    }
}
