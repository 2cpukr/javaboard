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
}
