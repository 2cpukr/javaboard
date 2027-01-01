package com.javaboard.config;

import com.javaboard.security.social.disconnect.SocialDisconnects;
import com.javaboard.service.mail.bounce.MailBounces;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Addresses other servers report to ({@code /webhooks/mail/**}, {@code /webhooks/social/**}): no session, no cookies, no CSRF token; the report's signature or token is the proof. */
@Configuration(proxyBeanMethods = false)
public class WebhookSecurityConfig {

    @Bean
    @Order(-2)
    SecurityFilterChain webhookSecurityFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(MailBounces.PATH + "**", SocialDisconnects.PATH + "**")
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .httpBasic(basic -> basic.disable())
                .build();
    }
}
