package com.javaboard.controller.message;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Puts {@link MessageLevelInterceptor} in front of the message pages and the app's messages (not member blocking). */
@Configuration(proxyBeanMethods = false)
public class MessageLevelWebConfig implements WebMvcConfigurer {

    private final MessageLevelInterceptor interceptor;

    public MessageLevelWebConfig(MessageLevelInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/messages/**", "/api/v1/messages", "/api/v1/messages/**")
                .excludePathPatterns("/api/v1/messages/blocks", "/api/v1/messages/blocks/**");
    }
}
