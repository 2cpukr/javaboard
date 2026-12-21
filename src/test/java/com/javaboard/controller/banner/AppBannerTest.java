package com.javaboard.controller.banner;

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
        long board = createGroup("app_board", "BOARD_TOP");
        long linked = createBanner(imageBanner(home, "앱배너", uploadPng(), "https://example.com/app", ""));
        long phoneOnly = createBanner(imageBanner(home, "폰전용", uploadPng(), null, ",\"device\":\"MOBILE\",\"sortOrder\":5"));
        createBanner(imageBanner(home, "PC전용", uploadPng(), null, ",\"device\":\"PC\""));
        createBanner(imageBanner(home, "예정", uploadPng(), null, ",\"startsAt\":\"2099-01-01T00:00\""));
        createBanner(adSenseBanner(home, "광고"));
        long onBoards = createBanner(imageBanner(board, "게시판배너", uploadPng(), null, ""));

        var response = appCall("GET", "/api/v1/banners?slot=HOME_TOP", null, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var json = JsonPath.parse(response.body());
        assertThat(json.<List<Integer>>read("$.banners[*].id")).containsExactly((int) linked, (int) phoneOnly);
        assertThat(json.<String>read("$.banners[0].clickUrl")).isEqualTo("/go/" + linked);
        assertThat(json.<String>read("$.banners[0].imageUrl")).startsWith("/site-images/");
        assertThat(json.<String>read("$.banners[0].alt")).isNotBlank();
        assertThat(json.<Object>read("$.banners[1].clickUrl")).isNull();
        assertThat(json.<String>read("$.seenPath")).isEqualTo("/go/seen");
        assertThat(JsonPath.<List<Integer>>read(appCall("GET", "/api/v1/banners?slot=BOARD_TOP", null, null).body(),
                "$.banners[*].id")).containsExactly((int) onBoards);
        assertThat(appCall("GET", "/api/v1/banners?slot=NOWHERE", null, null).statusCode()).isEqualTo(400);

        assertThat(send(request("/go/seen?i=" + linked + "," + phoneOnly).setHeader("User-Agent", "Dart/3.9 (dart:io)")
                .POST(HttpRequest.BodyPublishers.noBody())).statusCode()).isEqualTo(204);
        counter.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(impressions), 0) FROM banner_daily_stats "
                + "WHERE banner_id = ?", Long.class, linked)).isEqualTo(1);
    }
}
