package com.javaboard.service.block;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The default robots.txt keeps crawlers out of private areas and out of search results. */
class RobotsTxtDefaultTest {

    @Test
    void keepsCrawlersOutOfSearchResults() {
        assertThat(RobotsTxt.DEFAULT.lines()).contains("User-agent: *", "Disallow: /admin/",
                "Disallow: /search", "Disallow: /boards/*q=");
        assertThat(RobotsTxt.normalize(RobotsTxt.DEFAULT)).hasValue(RobotsTxt.DEFAULT);
    }

    @Test
    void theSitemapIsAddedUnlessAdministratorsWroteOne() {
        var address = "https://example.com/sitemap.xml";
        assertThat(RobotsTxt.withSitemap("User-agent: *\nDisallow: /a/", address))
                .isEqualTo("User-agent: *\nDisallow: /a/\n\nSitemap: " + address);
        assertThat(RobotsTxt.withSitemap("", address)).isEqualTo("Sitemap: " + address);
        var own = "User-agent: *\n sitemap: https://example.com/mine.xml";
        assertThat(RobotsTxt.withSitemap(own, address)).isEqualTo(own);
    }
}
