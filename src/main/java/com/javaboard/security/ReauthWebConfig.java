package com.javaboard.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Puts {@link ReauthRequiredInterceptor} in front of the member's own pages. */
@Configuration(proxyBeanMethods = false)
public class ReauthWebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new ReauthRequiredInterceptor()).addPathPatterns("/my/**");
    }
}
