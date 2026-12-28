package com.javaboard.controller.site;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.config.SecurityConfig;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.settings.GeneralSiteSettings;
import com.javaboard.service.settings.SiteTheme;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/** The site description in every site page's head, Google Analytics on public pages only, and the page policy that lets GA run. */
class SiteHeadTest extends WebIntegrationTest {

    private static final String SNIPPET = """
            <!-- Google tag (gtag.js) -->
            <script async src="https://www.googletagmanager.com/gtag/js?id=G-AB12CD34EF"></script>
            <script>
              window.dataLayer = window.dataLayer || [];
              function gtag(){dataLayer.push(arguments);}
              gtag('js', new Date());
              gtag('config', 'G-AB12CD34EF');
            </script>""";

    @Autowired
    private GeneralSiteSettings general;
    @Autowired
    private SiteAnalytics analytics;

    @AfterEach
    void reset() {
        set(SiteAnalytics.KEY, "");
        set(GeneralSiteSettings.DESCRIPTION_KEY, "커뮤니티 게시판");
    }

    @Test
    void sitePagesCarryTheSiteDescription() throws Exception {
        set(GeneralSiteSettings.DESCRIPTION_KEY, "하드웨어 이야기 & 장터");
        var home = send(htmlRequest("/").GET());
        assertThat(home.body()).contains("<meta name=\"description\" content=\"하드웨어 이야기 &amp; 장터\">");

        set(GeneralSiteSettings.DESCRIPTION_KEY, "");
        assertThat(send(htmlRequest("/").GET()).body()).doesNotContain("name=\"description\"");
    }

    @Test
    void onlyTheFirstPageCarriesTheOwnershipTagsAndTheyAreTheSitesOwn() throws Exception {
        siteSettings().keep("seo.naver_verification", "seo.google_verification");
        assertThat(send(htmlRequest("/").GET()).body()).doesNotContain("-site-verification");
        var naver = "0123456789abcdef0123456789abcdef01234567";
        var google = "AbCdEf-0123456789_abcdefghijklmnopqrstuvwxy";
        set("seo.naver_verification", naver);
        set("seo.google_verification", google);
        assertThat(send(htmlRequest("/").GET()).body()).satisfies(inOrder(
                "<meta name=\"naver-site-verification\" content=\"" + naver + "\">",
                "<meta name=\"google-site-verification\" content=\"" + google + "\">", "</head>"));
        for (var path : new String[] {"/login", "/legal/terms"}) {
            assertThat(send(htmlRequest(path).GET()).body()).as(path).doesNotContain("-site-verification");
        }
        set("seo.naver_verification", "\"><script>alert(1)</script>");
        assertThat(send(htmlRequest("/").GET()).body()).as("written around the settings screen: not a code")
                .doesNotContain("naver-site-verification", "alert(1)");
    }

    /** The other themes' colours are downloaded only on a site that uses one of them, after what they change. */
    @Test
    void aPageLoadsTheThemesFileOnlyInOneOfThem() throws Exception {
        for (var path : new String[] {"/", "/login", "/no-such-page"}) {
            assertThat(send(htmlRequest(path).GET()).body()).as(path).contains("/site-ui/site").doesNotContain("/site-ui/themes");
        }
        siteSettings().put(SiteTheme.KEY, "dark");
        for (var path : new String[] {"/", "/login", "/no-such-page"}) {
            assertThat(send(htmlRequest(path).GET()).body()).as(path).contains("data-theme=\"dark\"")
                    .satisfies(inOrder("/site-ui/site", "/site-ui/themes", "</head>"));
        }
    }

    @Test
    void analyticsRunsOnSitePagesOnlyWhenSet() throws Exception {
        var off = send(htmlRequest("/").GET());
        assertThat(off.body()).doesNotContain("googletagmanager", "analytics.js");
        assertThat(off.headers().firstValue("Content-Security-Policy")).hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);

        set(SiteAnalytics.KEY, "G-AB12CD34EF");
        for (var path : new String[] {"/", "/legal/terms"}) {
            var page = send(htmlRequest(path).GET());
            assertThat(page.body()).contains(
                    "<script async src=\"https://www.googletagmanager.com/gtag/js?id=G-AB12CD34EF\"></script>",
                    "data-id=\"G-AB12CD34EF\"", "/site-ui/analytics");
            assertThat(page.headers().firstValue("Content-Security-Policy").orElseThrow())
                    .contains("script-src 'self' https://*.googletagmanager.com;",
                            "connect-src 'self' https://*.google-analytics.com https://*.analytics.google.com https://*.googletagmanager.com;",
                            "img-src 'self' data: https://*.google-analytics.com")
                    .doesNotContain("unsafe-inline");
        }

        // Only public pages: not sign-in, recovery, search or the member's own pages (design review 04 S10).
        for (var path : new String[] {MEMBER_LOGIN, "/find-password", "/register", "/search?q=abc"}) {
            var page = send(htmlRequest(path).GET());
            assertThat(page.body()).as(path).doesNotContain("googletagmanager", "analytics.js");
            assertThat(page.headers().firstValue("Content-Security-Policy")).as(path).hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
        }

        var admin = send(htmlRequest(ADMIN_LOGIN).GET());
        assertThat(admin.body()).doesNotContain("googletagmanager");
        assertThat(admin.headers().firstValue("Content-Security-Policy")).hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
    }

    @Test
    void googlesSnippetIsReducedToItsMeasurementId() {
        var definition = new SiteAnalytics(new SettingCache(null, java.time.Duration.ZERO)).siteSettings().getFirst();
        assertThat(definition.normalizer().apply(SNIPPET)).hasValue("G-AB12CD34EF");
        assertThat(definition.normalizer().apply(" G-XY98ZW76 ")).hasValue("G-XY98ZW76");
        assertThat(definition.normalizer().apply("")).hasValue("");
        assertThat(definition.normalizer().apply("<script>alert(1)</script>")).isEmpty();
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
    }
}
