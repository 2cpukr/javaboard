package com.javaboard.config.session;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.jdbc.support.MetaDataAccessException;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.config.SessionRepositoryCustomizer;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.session.jdbc.MySqlJdbcIndexedSessionRepositoryCustomizer;
import org.springframework.session.jdbc.PostgreSqlJdbcIndexedSessionRepositoryCustomizer;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.DatabaseMetaData;

/**
 * Puts {@link LightSessions} between Spring Session and its JDBC store. An auto-configuration, because Spring Boot makes
 * the JDBC store only when the application has no session store of its own by then
 * ({@code META-INF/spring/...AutoConfiguration.imports}).
 */
@AutoConfiguration(after = JdbcSessionAutoConfiguration.class)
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

    /**
     * Lets two requests of one session add the same value at the same moment: a sign-in button pressed twice, or two
     * pages opened right after signing in. The store's plain insert refuses the later one, whose browser then got an
     * error page (409). Spring Session's own statement for the database in use keeps the later value instead; it has
     * none for H2 (tests), where the later one is still refused.
     */
    @Bean
    SessionRepositoryCustomizer<JdbcIndexedSessionRepository> valuesAddedTwice(DataSource dataSource)
            throws MetaDataAccessException {
        var product = JdbcUtils.extractDatabaseMetaData(dataSource, DatabaseMetaData::getDatabaseProductName);
        return switch (DatabaseDriver.fromProductName(product)) {
            case POSTGRESQL -> new PostgreSqlJdbcIndexedSessionRepositoryCustomizer();
            case MYSQL, MARIADB -> new MySqlJdbcIndexedSessionRepositoryCustomizer();
            default -> store -> { };
        };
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
