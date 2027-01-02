package com.javaboard.controller.banner;

import com.javaboard.dto.banner.ShownBanner;
import com.javaboard.service.banner.SiteBanners;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.HashMap;
import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/** 배너 위치 관리 (/admin/banner-slots): every slot, empty ones too, with its groups, how many banners show now, on or off. */
class BannerSlotsTest extends BannerTestSupport {

    @Autowired
    private SiteBanners siteBanners;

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
        assertThat(body.split("class=\"banner-slot-row\"", -1)).hasSize(9);
        assertThat(body).contains("data-slot=\"HOME_TOP\"", "그룹 slot_top", "게시 중 1 / 2", "그룹 slot_side",
                "게시 중 0 / 0", "empty-slot", "머리글 큰 배너");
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

    @Test
    void aSlotSwitchedOffShowsNothingOnTheSiteOrInTheAppAndComesBackAsItWas() throws Exception {
        long top = createGroup("switch_top", "HOME_TOP");
        long side = createGroup("switch_side", "SIDEBAR_BOTTOM");
        createBanner(imageBanner(top, "위 배너", uploadPng(), null, ""));
        createBanner(imageBanner(side, "옆 배너", uploadPng(), null, ""));
        int audited = switchesAudited();
        try {
            assertThat(home()).contains("data-slot=\"HOME_TOP\"", "data-slot=\"SIDEBAR_BOTTOM\"");
            assertThat(turn("HOME_TOP", "false")).isEqualTo(204);
            assertThat(turn("BOARD_TOP", "false")).isEqualTo(204);
            assertThat(off()).as("one slot's switch keeps the others'").isEqualTo("HOME_TOP,BOARD_TOP");
            assertThat(home()).doesNotContain("data-slot=\"HOME_TOP\"").contains("data-slot=\"SIDEBAR_BOTTOM\"");
            assertThat(send(request("/api/v1/banners?slot=HOME_TOP")).body()).contains("\"banners\":[]");
            assertThat(switchesAudited() - audited).isEqualTo(2);

            // The administrator's screens say so.
            assertThat(admin("/admin/banner-slots")).contains("class=\"place-off ");
            assertThat(admin("/admin/banner-groups")).contains("class=\"place-off ", "data-slot=\"HOME_TOP\" data-label=\"첫 화면 맨 위\" data-page=\"HOME\" data-pages=\"HOME\" data-phone=\"true\" data-app=\"true\" data-off=\"true\"");
            assertThat(admin("/admin/banners").split(">위치 꺼짐<", -1)).as("the banner in the slot only").hasSize(2);

            assertThat(turn("NOWHERE", "false")).isEqualTo(404);
            assertThat(turn("HOME_TOP", "null")).isEqualTo(400);
            assertThat(turn("HOME_TOP", "true")).isEqualTo(204);
            assertThat(home()).contains("data-slot=\"HOME_TOP\"");
        } finally {
            assertThat(turn("HOME_TOP", "true")).isEqualTo(204);
            assertThat(turn("BOARD_TOP", "true")).isEqualTo(204);
            assertThat(off()).isEmpty();
        }
    }

    @Test
    void aPlaceShowsOneBannerInTurnByItsShareOrKeepsTheFirst() throws Exception {
        long group = createGroup("turn_top", "HOME_TOP");
        long often = createBanner(imageBanner(group, "자주", uploadPng(), null, ",\"share\":80"));
        long seldom = createBanner(imageBanner(group, "가끔", uploadPng(), null, ",\"sortOrder\":1,\"share\":15"));
        long rare = createBanner(imageBanner(group, "드물게", uploadPng(), null, ",\"sortOrder\":3,\"share\":5"));
        long phones = createBanner(imageBanner(group, "폰", uploadPng(), null, ",\"sortOrder\":2,\"device\":\"MOBILE\",\"share\":100"));
        assertThat(turns("HOME_TOP", "true")).isEqualTo(204);

        var shown = new HashMap<Long, Integer>();
        for (int i = 0; i < 1000; i++) {
            shown.merge(only(siteBanners.show("HOME_TOP")), 1, Integer::sum);
        }
        assertThat(shown).as("never a phone's on a computer").containsOnlyKeys(often, seldom, rare);
        assertThat(shown.get(often)).as("80%%").isBetween(720, 880);
        assertThat(shown.get(seldom)).as("15%%").isBetween(90, 210);
        assertThat(home().split("data-item=", -1)).as("one on the page").hasSize(2);
        assertThat(JsonPath.<List<Integer>>read(send(request("/api/v1/banners?slot=HOME_TOP")).body(), "$.banners[*].id")).hasSize(1);
        assertThat(admin("/admin/banners")).as("on both kinds of screens").contains("PC 웹 80%, 모바일웹·앱 40%", "PC 웹 15%, 모바일웹·앱 8%", ">50%<")
                .doesNotContain("앞 배너에 가려짐");

        try {
            assertThat(turns("HOME_TOP", "false")).isEqualTo(204);
            for (int i = 0; i < 20; i++) {
                assertThat(only(siteBanners.show("HOME_TOP"))).isEqualTo(often);
            }
            assertThat(admin("/admin/banners").split("앞 배너에 가려짐", -1)).as("the other three").hasSize(4);
            assertThat(admin("/admin/banner-slots")).contains("게시 중 1 / 4");

            // Once the first one's period is over the next one shows, at once.
            assertThat(call("PUT", BANNERS + "/" + often, imageBanner(group, "자주", uploadPng(), null,
                    ",\"endsAt\":\"2026-01-01T00:00\"")).statusCode()).isEqualTo(200);
            assertThat(only(siteBanners.show("HOME_TOP"))).isEqualTo(seldom);
            assertThat(admin("/admin/banners").split("앞 배너에 가려짐", -1)).hasSize(3);

            assertThat(turns("NOWHERE", "false")).isEqualTo(404);
            assertThat(turns("HOME_TOP", "null")).isEqualTo(400);
        } finally {
            assertThat(turns("HOME_TOP", "true")).isEqualTo(204);
        }
        assertThat(phones).isPositive();
    }

    @Test
    void theListsSayWhyABannerInItsPeriodIsNotSeen() throws Exception {
        createBanner(imageBanner(createGroup("why_column", "HOME_COLUMN"), "자리 없는 배너", uploadPng(), null, ""));
        createBanner(imageBanner(createGroup("why_header", "HEADER_SMALL"), "폰 배너", uploadPng(), null, ",\"device\":\"MOBILE\""));
        createBanner(imageBanner(createGroup("why_side", "SIDEBAR_BOTTOM"), "옆 배너", uploadPng(), null, ""));
        // Its own switch is on: only the group keeps it off the site, now or later.
        long off = createGroup("why_group", "HOME_TOP,BOARD_TOP");
        createBanner(imageBanner(off, "꺼진 그룹 배너", uploadPng(), null, ""));
        createBanner(imageBanner(off, "꺼진 그룹 예약", uploadPng(), null, ",\"startsAt\":\"2999-01-01T00:00\""));
        createBanner(imageBanner(off, "그룹도 배너도 꺼짐", uploadPng(), null, ",\"active\":false"));
        createBanner(imageBanner(off, "꺼진 그룹의 끝난 배너", uploadPng(), null, ",\"endsAt\":\"2026-01-01T00:00\""));
        assertThat(call("PUT", GROUPS + "/" + off, """
                {"name":"꺼진 그룹","slots":["HOME_TOP","BOARD_TOP"],"active":false}""").statusCode()).isEqualTo(200);
        try {
            assertThat(turn("SIDEBAR_BOTTOM", "false")).isEqualTo(204);
            assertThat(admin("/admin/banners")).contains("나올 곳 없음", "휴대폰엔 없는 위치", "위치 꺼짐").doesNotContain(">게시 중<");
            assertThat(states()).as("the reason instead of the state").containsExactlyInAnyOrder("나올 곳 없음", "휴대폰엔 없는 위치", "위치 꺼짐",
                    "그룹 꺼짐", "그룹 꺼짐", "꺼짐", "종료");
            assertThat(admin("/admin/banner-groups")).contains("나올 곳 없음", "위치 꺼짐");
            assertThat(admin("/admin/banner-slots")).contains("나올 곳 없음", "게시 중 0 / 1").doesNotContain("게시 중 1 / 1");
        } finally {
            assertThat(turn("SIDEBAR_BOTTOM", "true")).isEqualTo(204);
        }
    }

    /** The group is put there, but not for the screens the banner is for; the lists name the screens a group is put there for. */
    @Test
    void aBannerForAScreenItsGroupIsNotPutInForIsNotSeen() throws Exception {
        long phones = createGroup("why_phones", "HOME_TOP:PHONE,HOME_TOP:APP");
        createBanner(imageBanner(phones, "PC용", uploadPng(), null, ",\"device\":\"PC\""));
        createBanner(imageBanner(createGroup("why_computers", "BOARD_TOP:PC"), "폰용", uploadPng(), null, ",\"device\":\"MOBILE\""));
        createBanner(adSenseBanner(createGroup("why_app", "COMMENTS_BOTTOM:APP"), "앱 애드센스"));
        assertThat(states()).containsExactlyInAnyOrder("PC 자리 없음", "모바일 자리 없음", "앱엔 애드센스 안 나옴");
        assertThat(admin("/admin/banners")).contains("첫 화면 맨 위 (모바일웹·앱)", "게시판 목록 맨 위 (PC 웹)", "글 보기 댓글 아래 (앱)");
        assertThat(admin("/admin/banner-slots")).contains("모바일웹·앱에만", "PC 웹에만", ">앱에만<");
        assertThat(admin("/admin/banner-groups")).contains(">모바일웹 · 앱<", ">PC 웹<", ">앱<");

        // The one for both shows on the screens the group has, in turn with those there only.
        createBanner(imageBanner(phones, "모두", uploadPng(), null, ",\"share\":30"));
        createBanner(imageBanner(phones, "모바일용", uploadPng(), null, ",\"device\":\"MOBILE\",\"share\":70"));
        assertThat(admin("/admin/banners")).contains(">30%<", ">70%<");
    }

    /** Its only place can be taken off a group, for another one to have: it stays, in none, and its banners show nowhere. */
    @Test
    void aGroupTakenOffItsLastPlaceShowsNowhere() throws Exception {
        long group = createGroup("placeless", "HEADER_LARGE");
        long banner = createBanner(imageBanner(group, "자리 잃은", uploadPng(), null, ""));
        createBanner(imageBanner(group, "자리 잃은 예약", uploadPng(), null, ",\"startsAt\":\"2999-01-01T00:00\""));
        createBanner(imageBanner(group, "자리 잃고 끝난", uploadPng(), null, ",\"endsAt\":\"2026-01-01T00:00\""));
        assertThat(home()).contains("자리 잃은 안내");
        var emptied = call("PUT", GROUPS + "/" + group, """
                {"name":"빈 그룹","slots":[]}""");
        assertThat(emptied.statusCode()).as(emptied.body()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(emptied.body(), "$.slots")).isEmpty();
        assertThat(home()).doesNotContain("자리 잃은 안내");
        createGroup("placed", "HEADER_LARGE");

        assertThat(admin("/admin/banner-groups")).satisfies(inOrder(">그룹 placed<", ">나올 곳 없음<", ">빈 그룹<"));
        assertThat(states()).containsExactlyInAnyOrder("나올 곳 없음", "나올 곳 없음", "종료");
        assertThat(admin("/admin/banners")).satisfies(inOrder(">빈 그룹</span>", ">나올 곳 없음</span>", "이름"));
        assertThat(admin("/admin/banner-slots")).doesNotContain("빈 그룹");
        assertThat(admin("/admin/banner-stats?banner=" + banner)).contains("자리 잃은", "나올 곳 없음");
    }

    @Test
    void aGroupShowsInEveryPlaceItIsPutInWithEachPlacesOwnRules() throws Exception {
        long board = createGroup("one_place", "BOARD_TOP");
        long many = createGroup("many_places", "HOME_TOP,COMMENTS_BOTTOM,HOME_COLUMN,HEADER_SMALL");
        putWithAnother(many, "BOARD_TOP"); // Both show there, the older group's first.
        long banner = createBanner(imageBanner(many, "여러 곳", uploadPng(), null, ",\"share\":80"));
        long beside = createBanner(imageBanner(board, "게시판만", uploadPng(), null, ",\"share\":20"));
        try {
            for (var slot : List.of("HOME_TOP", "COMMENTS_BOTTOM", "HEADER_SMALL")) {
                assertThat(only(siteBanners.show(slot))).isEqualTo(banner);
            }
            assertThat(only(siteBanners.showInColumn("many_places"))).isEqualTo(banner);
            assertThat(siteBanners.show("HEADER_LARGE")).isEmpty();
            for (var slot : List.of("HOME_TOP", "COMMENTS_BOTTOM")) {
                assertThat(send(request("/api/v1/banners?slot=" + slot)).body()).contains("\"id\":" + banner);
            }
            assertThat(admin("/admin/banners")).as("each place on its own").contains(">100%<", ">80%<", ">20%<", "나올 곳 없음", ">자리마다<", ">게시 중<")
                    .contains("여러 곳", ">첫 화면 맨 위 외 4곳<");

            // The other group is before it in one place only; a switched-off place leaves the others alone.
            assertThat(call("PUT", GROUPS + "/" + many, """
                    {"name":"뒤 그룹","slots":["HOME_TOP","BOARD_TOP","COMMENTS_BOTTOM"]}""").statusCode()).isEqualTo(200);
            assertThat(turns("BOARD_TOP", "false")).isEqualTo(204);
            assertThat(turn("COMMENTS_BOTTOM", "false")).isEqualTo(204);
            assertThat(only(siteBanners.show("BOARD_TOP"))).isEqualTo(beside);
            assertThat(only(siteBanners.show("HOME_TOP"))).isEqualTo(banner);
            assertThat(siteBanners.show("COMMENTS_BOTTOM")).isEmpty();
            assertThat(admin("/admin/banners")).contains("앞 배너에 가려짐", "위치 꺼짐", ">게시 중<");
            assertThat(turn("HOME_TOP", "false")).isEqualTo(204);
            assertThat(admin("/admin/banners")).contains("보이는 자리 없음");
        } finally {
            assertThat(turns("BOARD_TOP", "true")).isEqualTo(204);
            assertThat(turn("COMMENTS_BOTTOM", "true")).isEqualTo(204);
            assertThat(turn("HOME_TOP", "true")).isEqualTo(204);
        }
    }

    @Test
    void theLineWhereAdSenseIsBlockedIsChangedAndTakenAway() throws Exception {
        createBanner(adSenseBanner(createGroup("slot_blocked", "HOME_TOP"), "막힐 광고"));
        var first = "이 사이트는 광고로 운영됩니다. 광고 차단기에서 이 사이트를 허용해 주세요.";
        assertThat(admin("/admin/banner-slots")).contains("value=\"" + first + "\"");
        try {
            // A text is only ever a text, on the site and in the form.
            assertThat(blockedNotice("  허용해  주세요 <b>\\\"굵게\\\"</b> ")).isEqualTo(204);
            assertThat(home()).contains("data-note=\"허용해 주세요 &lt;b&gt;&quot;굵게&quot;&lt;/b&gt;\"");
            assertThat(admin("/admin/banner-slots")).contains("value=\"허용해 주세요 &lt;b&gt;&quot;굵게&quot;&lt;/b&gt;\"");

            assertThat(blockedNotice("가".repeat(101))).isEqualTo(400);
            assertThat(call("PUT", "/api/admin/banner-slots/blocked-notice", "{}").statusCode()).isEqualTo(400);

            assertThat(blockedNotice("")).isEqualTo(204);
            assertThat(home()).contains("adsbygoogle").doesNotContain("data-note");
            assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE action = 'SITE_SETTING_UPDATE' "
                    + "AND target_id = 'banner.blocked_notice'", Integer.class)).as("two changes, two refused").isEqualTo(2);
        } finally {
            assertThat(blockedNotice(first)).isEqualTo(204);
        }
    }

    private int blockedNotice(String text) throws Exception {
        return call("PUT", "/api/admin/banner-slots/blocked-notice", "{\"text\":\"" + text + "\"}").statusCode();
    }

    /** Where each banner of the list stands. */
    private List<String> states() throws Exception {
        return java.util.regex.Pattern.compile("class=\"showing-status[^>]*>([^<]+)<").matcher(admin("/admin/banners")).results()
                .map(found -> found.group(1)).toList();
    }

    private static long only(List<ShownBanner> banners) {
        assertThat(banners).hasSize(1);
        return banners.getFirst().id();
    }

    private int turns(String slot, String turns) throws Exception {
        return call("PUT", "/api/admin/banner-slots/" + slot + "/turns", "{\"turns\":" + turns + "}").statusCode();
    }

    private int turn(String slot, String on) throws Exception {
        return call("PUT", "/api/admin/banner-slots/" + slot + "/on", "{\"on\":" + on + "}").statusCode();
    }

    private int switchesAudited() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE action = 'SITE_SETTING_UPDATE' "
                + "AND target_id = 'banner.slots_off'", Integer.class);
    }

    private String off() {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'banner.slots_off'", String.class);
    }

    private String admin(String path) throws Exception {
        return send(request(path, admin(), PASSWORD).header("Accept", "text/html")).body();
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
