package com.javaboard.security;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.http.HttpRequest;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A site repository's SitePublicPages bean opens its GET pages to visitors; other unknown pages still ask to sign in. */
@Import(SitePublicPagesWebTest.SitePages.class)
class SitePublicPagesWebTest extends WebIntegrationTest {

    @TestConfiguration
    static class SitePages {
        @Bean
        SitePublicPages testSitePublicPages() {
            return () -> List.of("/site-open/*");
        }

        @Bean
        SitePageController testSitePageController() {
            return new SitePageController();
        }
    }

    @RestController
    static class SitePageController {
        @GetMapping({"/site-open/page", "/site-closed/page"})
        String page() {
            return "site page";
        }

        @PostMapping("/site-open/page")
        String post() {
            return "posted";
        }
    }

    @Test
    void aSitePublicPageOpensForVisitorsOnlyForGet() throws Exception {
        var open = send(htmlRequest("/site-open/page"));
        assertThat(open.statusCode()).isEqualTo(200);
        assertThat(open.body()).isEqualTo("site page");

        assertThat(location(send(htmlRequest("/site-closed/page")))).as("and back to it once signed in")
                .isEqualTo("/login?next=/site-closed/page");
        assertThat(send(htmlRequest("/site-open/page").POST(HttpRequest.BodyPublishers.noBody())).statusCode())
                .isNotEqualTo(200);
    }
}
