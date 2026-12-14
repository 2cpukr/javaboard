package com.javaboard.config.custom;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.resource.VersionResourceResolver;
import org.thymeleaf.IEngineConfiguration;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.FileTemplateResolver;
import org.thymeleaf.templateresolver.ITemplateResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * Puts the custom folder ({@link CustomFiles}) in front of the shipped screens: a template resolver that looks in
 * {@code custom/templates} first (order 0; the shipped resolver is order 1, {@code spring.thymeleaf.template-resolver-order})
 * and a {@code /site-ui/**} handler that serves {@code custom/static/site-ui} before the shipped files, with the same
 * content-hashed URLs and one-year private cache as every static file. Admin templates, the fragments they share and
 * the site files they load are never taken from here ({@link CustomFiles#isProtected}, {@link CustomFiles#isProtectedAsset}).
 */
@Configuration(proxyBeanMethods = false)
public class CustomScreensConfig implements WebMvcConfigurer {

    private final CustomFiles files;

    public CustomScreensConfig(CustomFiles files) {
        this.files = files;
    }

    @Bean
    ITemplateResolver customTemplateResolver(@Value("${spring.thymeleaf.cache:true}") boolean cache) {
        var resolver = new FileTemplateResolver() {
            @Override
            protected boolean computeResolvable(IEngineConfiguration configuration, String ownerTemplate, String template,
                                                Map<String, Object> attributes) {
                return !files.isProtected(template) && !template.contains("..")
                        && super.computeResolvable(configuration, ownerTemplate, template, attributes);
            }
        };
        resolver.setName("custom");
        resolver.setPrefix(files.templates() + "/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resolver.setCheckExistence(true);
        resolver.setCacheable(cache);
        resolver.setOrder(0);
        return resolver;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/" + CustomFiles.SITE_ASSETS + "/**")
                .addResourceLocations(files.siteAssets().toUri().toString(), "classpath:/static/" + CustomFiles.SITE_ASSETS + "/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .resourceChain(true)
                .addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"))
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        return isCustom(location) && files.isProtectedAsset(resourcePath) ? null
                                : super.getResource(resourcePath, location);
                    }
                });
    }

    private boolean isCustom(Resource location) {
        try {
            return location.isFile() && location.getFile().toPath().toAbsolutePath().normalize().equals(files.siteAssets());
        } catch (IOException e) {
            return false;
        }
    }
}
