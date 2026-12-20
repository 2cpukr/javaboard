package com.javaboard.security;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.block.HotlinkRules;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 외부 사이트 이미지 차단: an image a browser loads for another site's page is refused (403, nothing sent); the site's
 * own pages, a directly opened address, link preview robots and allowed sites still get it.
 */
class HotlinkFilterTest extends WebIntegrationTest {

    private static final String IMAGE = "/site-ui/icons/favicon-32.png";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private HotlinkRules rules;

    @AfterEach
    void defaults() {
        set(HotlinkRules.ENABLED_KEY, "true");
        set(HotlinkRules.ALLOWED_KEY, "");
    }

    private void set(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
    }

    private HttpResponse<String> image(String... headers) throws Exception {
        var request = request(IMAGE);
        for (int i = 0; i < headers.length; i += 2) {
            request.setHeader(headers[i], headers[i + 1]);
        }
        return send(request);
    }

    @Test
    void anotherSitesPageCannotShowOurImages() throws Exception {
        var crossSite = image("Sec-Fetch-Site", "cross-site", "Sec-Fetch-Dest", "image", "Accept", "image/avif,image/webp,*/*",
                "Referer", "https://elsewhere.example/post");
        assertThat(crossSite.statusCode()).isEqualTo(403);
        assertThat(crossSite.body()).isEmpty();

        // An older browser without Sec-Fetch headers: the Referer of another host.
        assertThat(image("Accept", "image/webp,*/*", "Referer", "https://elsewhere.example/post").statusCode()).isEqualTo(403);
    }

    @Test
    void ourPagesDirectOpeningAndPreviewRobotsStillGetThem() throws Exception {
        var own = image("Sec-Fetch-Site", "same-origin", "Sec-Fetch-Dest", "image", "Accept", "image/webp,*/*");
        assertThat(own.statusCode()).isEqualTo(200);
        assertThat(own.headers().firstValue("Cross-Origin-Resource-Policy")).hasValue("same-site");
        assertThat(image("Sec-Fetch-Site", "same-site", "Sec-Fetch-Dest", "image").statusCode()).isEqualTo(200);
        // Opening the address in the address bar.
        assertThat(image("Sec-Fetch-Site", "none", "Sec-Fetch-Dest", "document", "Accept", "text/html").statusCode()).isEqualTo(200);
        // A link preview robot sends none of the browser headers; no Referer is never blocked.
        assertThat(image("Accept", "image/*", "User-Agent", "facebookexternalhit/1.1").statusCode()).isEqualTo(200);
        assertThat(image("Accept", "image/webp,*/*", "Referer", "http://localhost/boards/free").statusCode()).isEqualTo(200);
    }

    @Test
    void allowedSitesAndTheSwitchOff() throws Exception {
        set(HotlinkRules.ALLOWED_KEY, "partner.example");
        assertThat(image("Sec-Fetch-Site", "cross-site", "Sec-Fetch-Dest", "image",
                "Referer", "https://blog.partner.example/a").statusCode()).isEqualTo(200);
        var other = image("Sec-Fetch-Site", "cross-site", "Sec-Fetch-Dest", "image", "Referer", "https://elsewhere.example/a");
        assertThat(other.statusCode()).isEqualTo(403);
        // With sites allowed, images carry no same-site policy (it would keep the allowed sites from drawing them).
        assertThat(image("Sec-Fetch-Site", "same-origin", "Sec-Fetch-Dest", "image").headers()
                .firstValue("Cross-Origin-Resource-Policy")).isEmpty();

        set(HotlinkRules.ENABLED_KEY, "false");
        assertThat(image("Sec-Fetch-Site", "cross-site", "Sec-Fetch-Dest", "image").statusCode()).isEqualTo(200);
    }

    @Test
    void allowedSitesMustBeHosts() {
        assertThat(HotlinkRules.parse("Partner.Example\nfoo.example")).hasValue(java.util.List.of("partner.example", "foo.example"));
        assertThat(HotlinkRules.parse("https://partner.example/")).isEmpty();
        assertThat(HotlinkRules.parse("")).hasValue(java.util.List.of());
    }
}
