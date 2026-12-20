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
        assertThat(body.split("class=\"banner-slot-row\"", -1)).hasSize(7);
        assertThat(body).contains("data-slot=\"HOME_TOP\"", "그룹 slot_top", "게시 중 1 / 2", "그룹 slot_side",
                "게시 중 0 / 0", "empty-slot", "site-header-only", "머리글 큰 배너");
        assertThat(body.indexOf("data-slot=\"HOME_TOP\"")).isLessThan(body.indexOf("data-slot=\"HEADER_LARGE\""));
    }
}
