package com.javaboard.security.menu;

import com.javaboard.security.github.GithubFlows;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Puts {@link AdminMenuInterceptor} in front of the admin pages and API (not the admin sign-in page). */
@Configuration(proxyBeanMethods = false)
public class AdminMenuWebConfig implements WebMvcConfigurer {

    private final AdminMenuAccess access;
    private final AdminMenuRegistry menus;

    public AdminMenuWebConfig(AdminMenuAccess access, AdminMenuRegistry menus) {
        this.access = access;
        this.menus = menus;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AdminMenuInterceptor(access, menus))
                .addPathPatterns("/admin/**", "/api/admin/**")
                .excludePathPatterns("/admin/login", "/admin/login/otp", "/admin/login/otp-setup", GithubFlows.START,
                        GithubFlows.CALLBACK);
    }
}
