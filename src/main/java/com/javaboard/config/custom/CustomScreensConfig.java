package com.javaboard.config.custom;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.resource.VersionResourceResolver;
import org.thymeleaf.IEngineConfiguration;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.AbstractConfigurableTemplateResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.FileTemplateResolver;
import org.thymeleaf.templateresolver.ITemplateResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * Puts the custom screens ({@link CustomFiles}) in front of the shipped ones: template resolvers that look in the
 * folder's {@code custom/templates} first (order 0), then in the jar's {@code custom/templates} (order 1; the shipped
 * resolver is order 2, {@code spring.thymeleaf.template-resolver-order}), and a {@code /site-ui/**} handler that serves
 * the folder's, then the jar's {@code custom/static/site-ui} before the shipped files, with the same content-hashed URLs
 * and one-year cache as every static file. Admin templates, the fragments they share and the site files they load are
 * never taken from either ({@link CustomFiles#isProtected}, {@link CustomFiles#isProtectedAsset}); the jar may only add
 * admin templates javaboard does not ship ({@link CustomFiles#isNewAdmin}).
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
                return allowed(template) && super.computeResolvable(configuration, ownerTemplate, template, attributes);
            }
        };
        return configure(resolver, "custom", files.templates() + "/", cache, 0);
    }

    @Bean
    ITemplateResolver packagedCustomTemplateResolver(@Value("${spring.thymeleaf.cache:true}") boolean cache) {
        var resolver = new ClassLoaderTemplateResolver() {
            @Override
            protected boolean computeResolvable(IEngineConfiguration configuration, String ownerTemplate, String template,
                                                Map<String, Object> attributes) {
                return (allowed(template) || files.isNewAdmin(template))
                        && super.computeResolvable(configuration, ownerTemplate, template, attributes);
            }
        };
        return configure(resolver, "custom-packaged", files.packagedTemplates(), cache, 1);
    }

    private boolean allowed(String template) {
        return !files.isProtected(template) && !template.contains("..");
    }

    private static ITemplateResolver configure(AbstractConfigurableTemplateResolver resolver, String name, String prefix,
                                               boolean cache, int order) {
        resolver.setName(name);
        resolver.setPrefix(prefix);
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resolver.setCheckExistence(true);
        resolver.setCacheable(cache);
        resolver.setOrder(order);
        return resolver;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/" + CustomFiles.SITE_ASSETS + "/**")
                .addResourceLocations(files.siteAssets().toUri().toString(), "classpath:/" + files.packagedSiteAssets(),
                        "classpath:/static/" + CustomFiles.SITE_ASSETS + "/")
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
        if (location instanceof ClassPathResource packaged) {
            return packaged.getPath().equals(files.packagedSiteAssets());
        }
        try {
            return location.isFile() && location.getFile().toPath().toAbsolutePath().normalize().equals(files.siteAssets());
        } catch (IOException e) {
            return false;
        }
    }
}
