package com.javaboard.controller.site;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The footer's contents alone (/site-footer), which a footer folded on phones loads when it is opened, and how a
 * phone's request is told from a wide screen's ({@link PhoneRequest}).
 */
class SiteFooterTest extends WebIntegrationTest {

    @Test
    void anyoneGetsTheFootersContentsWithoutThePageAroundThem() throws Exception {
        var response = get(browser(), SiteFooterController.PATH);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("private, max-age=60");
        assertThat(response.body()).contains("/policies/privacy", "All rights reserved")
                .doesNotContain("<html", "id=\"site-footer\"", "id=\"site-sidebar\"");
    }

    @Test
    void theWholePageStillCarriesTheFooter() throws Exception {
        assertThat(get(browser(), "/").body()).contains("id=\"site-footer\"", "All rights reserved")
                .doesNotContain("id=\"site-info\"");
    }

    @Test
    void aPhonesPageCarriesNoFooterButTheButtonInTheMenuThatFetchesIt() throws Exception {
        var html = browser().send(htmlRequest("/").header("Sec-CH-UA-Mobile", "?1").GET().build(),
                java.net.http.HttpResponse.BodyHandlers.ofString()).body();
        assertThat(html).doesNotContain("id=\"site-footer\"", "All rights reserved")
                .containsPattern("<section id=\"site-info\">\\s*<button type=\"button\" data-fold-toggle aria-controls=\"site-info-body\""
                        + "[^>]*data-fold-src=\"/site-footer\"")
                .contains("<div id=\"site-info-body\" class=\"hidden\">");
    }

    @Test
    void aPhoneSaysSoInTheClientHintOrItsUserAgent() {
        assertThat(PhoneRequest.phone(with("Sec-CH-UA-Mobile", "?1"))).isTrue();
        assertThat(PhoneRequest.phone(with("User-Agent",
                "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 Safari/604.1"))).isTrue();
        assertThat(PhoneRequest.phone(with("User-Agent", "Mozilla/5.0 (Linux; Android 15) Chrome/131.0 Mobile Safari/537.36"))).isTrue();
    }

    @Test
    void everythingElseGetsTheWholePage() {
        assertThat(PhoneRequest.phone(new MockHttpServletRequest())).isFalse();
        assertThat(PhoneRequest.phone(with("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0 Safari/537.36"))).isFalse();
        // The hint wins: a phone browser asked for the desktop site sends ?0.
        var desktopMode = with("Sec-CH-UA-Mobile", "?0");
        desktopMode.addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 15) Chrome/131.0 Mobile Safari/537.36");
        assertThat(PhoneRequest.phone(desktopMode)).isFalse();
    }

    private static MockHttpServletRequest with(String header, String value) {
        var request = new MockHttpServletRequest();
        request.addHeader(header, value);
        return request;
    }
}
