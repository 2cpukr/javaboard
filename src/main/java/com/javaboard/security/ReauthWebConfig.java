package com.javaboard.security;

import com.javaboard.service.member.reauth.PasswordReauth;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Puts {@link ReauthRequiredInterceptor} in front of the member's own pages, and {@link KeptSignInDay} in front of every page. */
@Configuration(proxyBeanMethods = false)
public class ReauthWebConfig implements WebMvcConfigurer {

    private final KeptSignInDay keptSignInDay;
    private final PasswordReauth passwords;

    public ReauthWebConfig(KeptSignInDay keptSignInDay, PasswordReauth passwords) {
        this.keptSignInDay = keptSignInDay;
        this.passwords = passwords;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(keptSignInDay);
        registry.addInterceptor(new ReauthRequiredInterceptor(passwords)).addPathPatterns("/my/**");
    }
}
