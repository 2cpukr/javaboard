package com.javaboard.controller.banner;

import com.javaboard.controller.admin.AdminWebTestSupport;
import com.javaboard.service.banner.AdsTxt;
import com.javaboard.service.block.UserAgentRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** /ads.txt and /app-ads.txt say what an administrator saved on the settings screen, each its own, to anyone; without a text there is
 * no such page. */
class AdsTxtTest extends AdminWebTestSupport {

    private static final String LINE = "google.com, pub-0000000000000000, DIRECT, f08c47fec0942fa0";

    @BeforeAll
    void keepSettings() {
        siteSettings().keep(AdsTxt.KEY, AdsTxt.APP_KEY);
        siteSettings().keep(UserAgentRules.RULES_KEY);
    }

    private HttpResponse<String> save(String key, String value) throws Exception {
        return put("test-super-admin", "{\"settingKey\":\"%s\",\"settingValue\":\"%s\"}".formatted(key, value), true);
    }

    private HttpResponse<String> visit(String userAgent) throws Exception {
        return visit("/ads.txt", userAgent);
    }

    private HttpResponse<String> visit(String path, String userAgent) throws Exception {
        return send(htmlRequest(path).setHeader(HttpHeaders.USER_AGENT, userAgent).GET());
    }

    @Test
    void aVisitorReadsTheSavedLinesAndNothingIsThereWithoutThem() throws Exception {
        assertThat(save(AdsTxt.KEY, "").statusCode()).isEqualTo(200);
        assertThat(visit("Mozilla/5.0 Firefox/133.0").statusCode()).as("not the sign-in page").isEqualTo(404);

        assertThat(save(AdsTxt.KEY, "  " + LINE + "  ").statusCode()).isEqualTo(200);
        var shown = visit("Mozilla/5.0 Firefox/133.0");
        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).isEqualTo(LINE + "\n");
        assertThat(shown.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValueSatisfying(type ->
                assertThat(type).startsWith("text/plain"));

        var refused = save(AdsTxt.KEY, LINE.replace("pub-", "ca-pub-"));
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("ca- 없이 pub-로");
        assertThat(visit("Mozilla/5.0 Firefox/133.0").body()).as("the saved lines stay").isEqualTo(LINE + "\n");
    }

    @Test
    void theAppsLinesAreTheirOwn() throws Exception {
        assertThat(save(AdsTxt.KEY, LINE).statusCode()).isEqualTo(200);
        assertThat(save(AdsTxt.APP_KEY, "").statusCode()).isEqualTo(200);
        assertThat(visit("/app-ads.txt", "Mozilla/5.0 Firefox/133.0").statusCode()).isEqualTo(404);
        var line = LINE.replace("0000,", "0001,");
        assertThat(save(AdsTxt.APP_KEY, line).statusCode()).isEqualTo(200);
        assertThat(visit("/app-ads.txt", "Mozilla/5.0 Firefox/133.0").body()).isEqualTo(line + "\n");
        assertThat(visit("/ads.txt", "Mozilla/5.0 Firefox/133.0").body()).isEqualTo(LINE + "\n");
        assertThat(save(AdsTxt.APP_KEY, "<script>").statusCode()).isEqualTo(400);
    }

    @Test
    void aBlockedUserAgentStillReadsIt() throws Exception {
        assertThat(save(AdsTxt.KEY, LINE).statusCode()).isEqualTo(200);
        assertThat(save(UserAgentRules.RULES_KEY, "adstxt-reader").statusCode()).isEqualTo(200);
        assertThat(send(htmlRequest("/").setHeader(HttpHeaders.USER_AGENT, "AdsTxt-Reader/1.0").GET()).statusCode()).isEqualTo(403);
        assertThat(visit("AdsTxt-Reader/1.0").statusCode()).isEqualTo(200);
        assertThat(visit("/app-ads.txt", "AdsTxt-Reader/1.0").statusCode()).isNotEqualTo(403);
    }
}
