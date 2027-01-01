package com.javaboard.config;

import org.springframework.stereotype.Component;
import org.thymeleaf.cache.StandardCacheManager;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * Keeps the parsed expressions of the templates ({@code ${...}}, {@code ~{...}}) of all the pages in use. Thymeleaf's own
 * limit is 500, fewer than a few pages have together: the oldest went out as the next page was drawn, and every request
 * parsed the same expressions again (1 to 2 ms of each page, measured 2027-01-01). They are softly referenced, so they
 * give way when memory runs short.
 */
@Component
public class PageExpressionCache {

    static final int MOST = 5_000;

    PageExpressionCache(SpringTemplateEngine engine) {
        var caches = new StandardCacheManager();
        caches.setExpressionCacheMaxSize(MOST);
        engine.setCacheManager(caches);
    }
}
