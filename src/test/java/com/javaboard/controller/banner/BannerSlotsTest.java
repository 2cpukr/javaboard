package com.javaboard.controller.banner;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 배너 위치 (/admin/banner-slots): every slot, empty ones too, with its groups and how many banners show now. */
class BannerSlotsTest extends BannerTestSupport {

    @Override
    protected String admin() {
        return "banner-slots-admin";
    }

    @Test
    void everySlotIsListedWithItsGroupsAndLiveBanners() throws Exception {
        long top = createGroup("slot_top", "HOME_TOP");
        createGroup("slot_side", "SIDEBAR_BOTTOM");
        var image = uploadPng();
        createBanner(imageBanner(top, "지금 배너", image, null, ""));
        createBanner(imageBanner(top, "꺼진 배너", image, null, "").replace("\"active\":true", "\"active\":false"));

        var page = send(request("/admin/banner-slots", admin(), PASSWORD).header("Accept", "text/html"));
        assertThat(page.statusCode()).isEqualTo(200);
        var body = page.body();
        assertThat(body.split("class=\"banner-slot-row\"", -1)).hasSize(8);
        assertThat(body).contains("data-slot=\"HOME_TOP\"", "그룹 slot_top", "게시 중 1 / 2", "그룹 slot_side",
                "게시 중 0 / 0", "empty-slot", "site-header-only", "머리글 큰 배너");
        assertThat(body.indexOf("data-slot=\"HOME_TOP\"")).isLessThan(body.indexOf("data-slot=\"HEADER_LARGE\""));
    }

    @Test
    void aSlotsMouseEffectIsChosenAloneAndShownOnTheSite() throws Exception {
        long top = createGroup("hover_top", "HOME_TOP");
        createBanner(imageBanner(top, "효과 배너", uploadPng(), "https://example.com/", ""));
        try {
            assertThat(home()).contains("data-slot=\"HOME_TOP\"").doesNotContain("data-hover"); // none at first

            assertThat(hover("BOARD_TOP", "zoom")).isEqualTo(204);
            assertThat(hover("HOME_TOP", "lift")).isEqualTo(204);
            assertThat(stored()).isEqualTo("HOME_TOP=lift,BOARD_TOP=zoom"); // one slot's choice keeps the others'
            assertThat(home()).contains("data-hover=\"lift\"");
            assertThat(send(request("/admin/banner-slots", admin(), PASSWORD).header("Accept", "text/html")).body())
                    .contains("<option value=\"zoom\" selected=\"selected\">그림 커지기</option>");

            assertThat(hover("HOME_TOP", "spin")).isEqualTo(400);
            assertThat(hover("NOWHERE", "lift")).isEqualTo(404);
            assertThat(hover("HOME_TOP", "none")).isEqualTo(204);
            assertThat(stored()).isEqualTo("BOARD_TOP=zoom");
            assertThat(home()).doesNotContain("data-hover");
        } finally {
            assertThat(hover("HOME_TOP", "none")).isEqualTo(204);
            assertThat(hover("BOARD_TOP", "none")).isEqualTo(204);
        }
    }

    private int hover(String slot, String effect) throws Exception {
        return call("PUT", "/api/admin/banner-slots/" + slot + "/hover", "{\"hover\":\"" + effect + "\"}").statusCode();
    }

    private String stored() {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'banner.hover_effects'",
                String.class);
    }

    private String home() throws Exception {
        return send(htmlRequest("/")).body();
    }
}
