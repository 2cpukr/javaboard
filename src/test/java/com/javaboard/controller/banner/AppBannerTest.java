package com.javaboard.controller.banner;

import com.javaboard.support.TestPictures;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.http.HttpRequest;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Banners in the member app ({@code GET /api/v1/banners}): a place's image banners for a phone, counted as on the web. */
class AppBannerTest extends BannerTestSupport {

    @Override
    protected String admin() {
        return "app-banner-admin";
    }

    @Test
    void theAppGetsThePhoneImageBannersOfAPlaceAndReportsThemAsSeen() throws Exception {
        long home = createGroup("app_home", "HOME_TOP");
        long comments = createGroup("app_comments", "COMMENTS_BOTTOM");
        long board = createGroup("app_board", "BOARD_TOP");
        long linked = createBanner(imageBanner(home, "앱배너", uploadPng(TestPictures.png(3, 2)), "https://example.com/app", ""));
        long phoneOnly = createBanner(imageBanner(comments, "폰전용", uploadPng(), null, ",\"device\":\"MOBILE\""));
        createBanner(imageBanner(home, "PC전용", uploadPng(), null, ",\"device\":\"PC\""));
        createBanner(imageBanner(home, "예정", uploadPng(), null, ",\"startsAt\":\"2099-01-01T00:00\""));
        createBanner(adSenseBanner(home, "광고"));
        long onBoards = createBanner(imageBanner(board, "게시판배너", uploadPng(), null, ""));

        var response = appCall("GET", "/api/v1/banners?slot=HOME_TOP", null, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var json = JsonPath.parse(response.body());
        assertThat(json.<List<Integer>>read("$.banners[*].id")).as("one, and no AdSense").containsExactly((int) linked);
        assertThat(json.<String>read("$.banners[0].clickUrl")).isEqualTo("/go/" + linked + "-HOME_TOP");
        assertThat(json.<String>read("$.banners[0].imageUrl")).startsWith("/site-images/");
        assertThat(json.<String>read("$.banners[0].alt")).isNotBlank();
        // The picture's own size, so the app keeps its room until it arrives.
        assertThat(json.<Integer>read("$.banners[0].width")).isEqualTo(3);
        assertThat(json.<Integer>read("$.banners[0].height")).isEqualTo(2);
        var phone = JsonPath.parse(appCall("GET", "/api/v1/banners?slot=COMMENTS_BOTTOM", null, null).body());
        assertThat(phone.<List<Integer>>read("$.banners[*].id")).containsExactly((int) phoneOnly);
        assertThat(phone.<Object>read("$.banners[0].clickUrl")).isNull();
        assertThat(json.<String>read("$.seenPath")).isEqualTo("/go/seen");
        assertThat(JsonPath.<List<Integer>>read(appCall("GET", "/api/v1/banners?slot=BOARD_TOP", null, null).body(),
                "$.banners[*].id")).containsExactly((int) onBoards);
        assertThat(appCall("GET", "/api/v1/banners?slot=NOWHERE", null, null).statusCode()).isEqualTo(400);

        // The app keeps the day's mark it is given in a header (no cookies) and reports once more with it.
        var given = send(seen(linked + "-HOME_TOP," + phoneOnly + "-COMMENTS_BOTTOM"));
        assertThat(given.statusCode()).isEqualTo(202);
        var mark = given.headers().firstValue("X-Daily-Mark").orElseThrow();
        for (int again = 0; again < 3; again++) {
            assertThat(send(seen(linked + "-HOME_TOP," + phoneOnly + "-COMMENTS_BOTTOM").header("X-Daily-Mark", mark)).statusCode()).isEqualTo(204);
        }
        counter.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(impressions), 0) FROM banner_daily_stats "
                + "WHERE banner_id = ?", Long.class, linked)).isEqualTo(1);
    }

    private HttpRequest.Builder seen(String ids) {
        return request("/go/seen?i=" + ids).setHeader("User-Agent", "Dart/3.9 (dart:io)").header("X-App-Platform", "android")
                .POST(HttpRequest.BodyPublishers.noBody());
    }
}
