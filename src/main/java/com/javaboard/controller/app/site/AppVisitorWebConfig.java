package com.javaboard.controller.app.site;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Puts {@link AppVisitorInterceptor} in front of the member app's API. */
@Configuration(proxyBeanMethods = false)
public class AppVisitorWebConfig implements WebMvcConfigurer {

    private final AppVisitorInterceptor interceptor;

    public AppVisitorWebConfig(AppVisitorInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/api/v1/**");
    }
}
