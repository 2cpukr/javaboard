package com.javaboard.config;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.thymeleaf.cache.ExpressionCacheKey;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What the pages' templates say is parsed once, however many pages are open at the same time ({@link PageExpressionCache}). */
class PageExpressionCacheTest extends WebIntegrationTest {

    /** More than Thymeleaf's own limit keeps. */
    private static final int THYMELEAF_LIMIT = 500;
    private static final List<String> PAGES = List.of("/", "/my", "/my/articles", "/my/points", "/my/sign-ins",
            "/notifications", "/messages/inbox", "/attendance", "/rankings");

    @Autowired
    private SpringTemplateEngine engine;

    @Test
    void pagesOpenedAgainParseNothingAgain() throws Exception {
        members().member("expr_cache_m1", "Expr!cache1", "식캐시회원");
        var browser = browser();
        loginMember(browser, "expr_cache_m1", "Expr!cache1");
        open(browser);
        engine.getCacheManager().getExpressionCache().clear();

        open(browser);
        var parsed = kept();
        open(browser);

        assertThat(parsed).hasSizeGreaterThan(THYMELEAF_LIMIT).hasSizeLessThan(PageExpressionCache.MOST);
        assertThat(kept()).isEqualTo(parsed);
    }

    private void open(HttpClient browser) throws Exception {
        for (var page : PAGES) {
            assertThat(get(browser, page).statusCode()).as(page).isEqualTo(200);
        }
    }

    private Set<ExpressionCacheKey> kept() {
        return Set.copyOf(engine.getCacheManager().getExpressionCache().keySet());
    }
}
