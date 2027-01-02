package com.javaboard.controller.banner;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.banner.BannerStatsRow;
import com.javaboard.dto.common.ItemDayStats;
import com.javaboard.dto.common.ItemPlaceStats;
import com.javaboard.service.banner.BannerFolderUse;
import com.javaboard.service.banner.BannerImageCleanup;
import com.javaboard.service.banner.BannerImageStore;
import com.javaboard.service.banner.BannerSettings;
import com.javaboard.service.banner.BannerStatsQueryService;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.system.FileCleanupGuard;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.javaboard.support.TestPictures.noise;
import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Banner groups, banners, uploaded images, the statistics interval and the statistics page on the admin screens.
 */
class BannerAdminTest extends BannerTestSupport {

    @Autowired
    private BannerSettings settings;

    @Autowired
    private BannerImageCleanup imageCleanup;

    @Autowired
    private BannerImageStore images;

    @Autowired
    private List<BannerFolderUse> uses;

    @Autowired
    private BannerStatsQueryService statistics;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @Override
    protected String admin() {
        return "banner-admin";
    }

    private HttpResponse<String> image(String url) throws Exception {
        return send(request(url).GET());
    }

    @Test
    void groupsAreCreatedChangedAndDeletedOnceEmpty() throws Exception {
        var response = call("POST", GROUPS, """
                {"code":" Main_Top ","name":" 메인 상단 ","slots":["HOME_TOP"],"active":true}""");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        long id = json.read("$.id", Long.class);
        assertThat(json.read("$.code", String.class)).isEqualTo("main_top");
        assertThat(json.read("$.name", String.class)).isEqualTo("메인 상단");
        assertThat(json.<List<String>>read("$.slots")).as("named alone: on every screen that has it")
                .containsExactly("HOME_TOP:PC", "HOME_TOP:PHONE", "HOME_TOP:APP");
        assertThat(lastAudit("BANNER_GROUP_CREATE")).containsEntry("target_id", String.valueOf(id));

        assertProblem(call("POST", GROUPS, """
                {"code":"main_top","name":"x","slots":["HOME_TOP"]}"""), 409, GROUPS, "이미 사용 중인 그룹 코드입니다.");
        assertThat(call("POST", GROUPS, """
                {"code":"9bad","name":"x","slots":["HOME_TOP"]}""").statusCode()).isEqualTo(400);
        assertThat(call("POST", GROUPS, """
                {"code":"no_slot","name":"x"}""").statusCode()).isEqualTo(400);
        var none = call("POST", GROUPS, """
                {"code":"no_slot","name":"x","slots":[]}""");
        assertThat(none.statusCode()).isEqualTo(400);
        assertThat(none.body()).contains("표시 위치를 하나 이상 고르세요.");
        assertThat(call("POST", GROUPS, """
                {"code":"no_slot","name":"x","slots":[null]}""").statusCode()).isEqualTo(400);
        for (var bad : List.of("NOWHERE", "HOME_TOP:TV", "HOME_TOP:", "NOWHERE:PC", "HEADER_LARGE:PHONE", "ARTICLE_TOP:APP")) {
            assertThat(call("POST", GROUPS, """
                    {"code":"bad_slot","name":"x","slots":["%s"]}""".formatted(bad)).statusCode()).as(bad).isEqualTo(400);
        }

        var updated = call("PUT", GROUPS + "/" + id, """
                {"code":"ignored","name":"사이드","slots":["SIDEBAR_BOTTOM"],"active":false}""");
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat(JsonPath.parse(updated.body()).read("$.code", String.class)).isEqualTo("main_top");
        assertThat(JsonPath.parse(updated.body()).<List<String>>read("$.slots")).containsExactly("SIDEBAR_BOTTOM:PC");
        assertThat(lastAudit("BANNER_GROUP_UPDATE")).containsEntry("target_id", String.valueOf(id));

        long banner = createBanner(adSenseBanner(id, "광고"));
        assertProblem(call("DELETE", GROUPS + "/" + id, ""), 409, GROUPS + "/" + id,
                "배너가 있는 그룹은 삭제할 수 없습니다. 배너 수정에서 이 그룹의 체크를 풀거나, 그룹을 꺼 두세요.");
        assertThat(call("DELETE", BANNERS + "/" + banner, "").statusCode()).isEqualTo(204);
        assertThat(call("DELETE", GROUPS + "/" + id, "").statusCode()).isEqualTo(204);
        assertThat(lastAudit("BANNER_GROUP_DELETE")).containsEntry("target_id", String.valueOf(id));
        assertThat(call("DELETE", GROUPS + "/" + id, "").statusCode()).isEqualTo(404);
    }

    /** A form filled before the group was changed elsewhere, in any value or place, does not put the older ones back. */
    @Test
    void anOlderFormDoesNotOverwriteAChangedGroup() throws Exception {
        var made = JsonPath.parse(call("POST", GROUPS, """
                {"code":"revised","name":"처음","slots":["HOME_TOP"]}""").body());
        var group = GROUPS + "/" + made.read("$.id", Long.class);
        String first = made.read("$.revision", String.class);
        String change = """
                {"name":"%s","slots":["HOME_TOP","BOARD_TOP"],"revision":"%s"}""";
        assertThat(call("PUT", group + "/slots/BOARD_TOP", "").statusCode()).isEqualTo(200);
        assertProblem(call("PUT", group, change.formatted("옛 창", first)), 409, group,
                "그사이 다른 창에서 이 그룹이 바뀌었습니다. 이 창을 닫고 다시 열면 지금 값이 보입니다.");

        String second = JsonPath.parse(call("PUT", group, """
                {"name":"처음","slots":["HOME_TOP","BOARD_TOP"]}""").body()).read("$.revision", String.class);
        assertThat(second).isNotEqualTo(first);
        var saved = call("PUT", group, change.formatted("새 창", second));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.name", String.class)).isEqualTo("새 창");
        assertThat(JsonPath.parse(saved.body()).read("$.revision", String.class)).isNotEqualTo(second);
        assertThat(call("DELETE", group, "").statusCode()).isEqualTo(204);
    }

    /** Without a code the first place names the group, and one more place is added without touching the others. */
    @Test
    void aGroupIsMadeWithoutACodeAndGetsOneMorePlace() throws Exception {
        var ids = new ArrayList<Long>();
        for (var places : List.of(List.of("BOARD_TOP:PC", "COMMENTS_BOTTOM:PHONE", "COMMENTS_BOTTOM:APP"), List.of("BOARD_TOP:APP"))) {
            var made = call("POST", GROUPS, """
                    {"code":" ","name":"게시판 상단","slots":["%s"]}""".formatted(String.join("\",\"", places.reversed())));
            assertThat(made.statusCode()).as(made.body()).isEqualTo(201);
            assertThat(JsonPath.<String>read(made.body(), "$.code")).isEqualTo(ids.isEmpty() ? "board_top" : "board_top_2");
            assertThat(JsonPath.<List<String>>read(made.body(), "$.slots")).isEqualTo(places);
            ids.add(JsonPath.parse(made.body()).read("$.id", Long.class));
        }
        String path = GROUPS + "/" + ids.getFirst() + "/slots/";
        for (int i = 0; i < 2; i++) { // Again changes nothing.
            var added = call("PUT", path + "BOARD_TOP:PHONE", "");
            assertThat(added.statusCode()).as(added.body()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(added.body(), "$.slots")).as("on that screen only")
                    .containsExactly("BOARD_TOP:PC", "BOARD_TOP:PHONE", "COMMENTS_BOTTOM:PHONE", "COMMENTS_BOTTOM:APP");
        }
        assertThat(JsonPath.<List<String>>read(call("PUT", path + "COMMENTS_BOTTOM", "").body(), "$.slots")).as("without a screen on every one")
                .containsExactly("BOARD_TOP:PC", "BOARD_TOP:PHONE", "COMMENTS_BOTTOM:PC", "COMMENTS_BOTTOM:PHONE", "COMMENTS_BOTTOM:APP");
        assertThat(lastAudit("BANNER_GROUP_UPDATE")).containsEntry("target_id", String.valueOf(ids.getFirst()));
        for (var bad : List.of("NOWHERE", "SIDEBAR_BOTTOM:PHONE")) {
            assertThat(call("PUT", path + bad, "").statusCode()).as(bad).isEqualTo(400);
        }
        assertThat(call("PUT", GROUPS + "/999999/slots/HOME_TOP", "").statusCode()).isEqualTo(404);
    }

    /** A place on a kind of screen is one group's at a time: no other is put there, in any way, until that one is taken off it. */
    @Test
    void aPlaceAnotherGroupHasIsRefused() throws Exception {
        String first = GROUPS + "/" + createGroup("taken_first", "HOME_TOP:PC,HOME_TOP:PHONE,SIDEBAR_BOTTOM,HOME_COLUMN");
        // The screen the other has not chosen, and between the home page's boxes, where each has places of its own.
        String second = GROUPS + "/" + createGroup("taken_second", "HOME_TOP:APP,HOME_COLUMN");
        String refusal = "같은 때에 다른 그룹이 쓰는 자리입니다. 그 그룹을 끄거나 거기서 먼저 빼 주세요: ";
        assertProblem(call("POST", GROUPS, group(true, "HOME_TOP", "SIDEBAR_BOTTOM")), 409, GROUPS, refusal
                + "'그룹 taken_first' 그룹의 첫 화면 맨 위(PC 웹·모바일웹), 사이드바 하단(PC 웹), '그룹 taken_second' 그룹의 첫 화면 맨 위(앱)");
        assertProblem(call("PUT", second, group(true, "HOME_TOP:APP", "HOME_TOP:PC")), 409, second,
                refusal + "'그룹 taken_first' 그룹의 첫 화면 맨 위(PC 웹)");
        assertProblem(call("PUT", second + "/slots/SIDEBAR_BOTTOM", ""), 409, second + "/slots/SIDEBAR_BOTTOM",
                refusal + "'그룹 taken_first' 그룹의 사이드바 하단(PC 웹)");

        // One that is switched off leaves its places to others, and is not switched on again before they are off or gone from there.
        assertThat(call("PUT", first + "/on", "{\"on\":false}").statusCode()).isEqualTo(204);
        assertThat(call("PUT", second + "/slots/HOME_TOP:PC", "").statusCode()).isEqualTo(200);
        assertProblem(call("PUT", first + "/on", "{\"on\":true}"), 409, first + "/on",
                "같은 자리를 쓰는 그룹이 켜져 있습니다. 그 그룹을 먼저 꺼 주세요: '그룹 taken_second' 그룹의 첫 화면 맨 위(PC 웹)");
        assertThat(call("PUT", first, group(true, "HOME_TOP:PC")).statusCode()).as("nor in its form").isEqualTo(409);
        assertThat(call("PUT", second + "/on", "{\"on\":false}").statusCode()).isEqualTo(204);
        assertThat(call("PUT", first + "/on", "{\"on\":true}").statusCode()).isEqualTo(204);
    }

    /** One group follows another in the same place when their periods do not meet, and banners show within their group's alone. */
    @Test
    void groupsShareAPlaceOneAfterTheOther() throws Exception {
        String days = """
                {"name":"%s","slots":["HOME_TOP"],"active":true,"startsAt":%s,"endsAt":%s}""";
        long now = createGroup("days_now", "HOME_TOP");
        String first = GROUPS + "/" + now;
        createBanner(imageBanner(now, "지금 배너", uploadPng(), null, ""));
        assertThat(call("POST", GROUPS, days.formatted("다음", "\"2999-01-10T00:00\"", "null")).statusCode()).as("the first never ends").isEqualTo(409);
        assertThat(call("PUT", first, days.formatted("지금", "null", "\"2999-01-10T00:00\"")).statusCode()).isEqualTo(200);
        var next = call("POST", GROUPS, days.formatted("다음", "\"2999-01-10T00:00\"", "null"));
        assertThat(next.statusCode()).as(next.body()).isEqualTo(201);
        assertThat(JsonPath.<String>read(next.body(), "$.status")).isEqualTo("SCHEDULED");
        assertThat(call("PUT", first, days.formatted("지금", "null", "\"2999-01-10T00:01\"")).statusCode()).as("a minute together").isEqualTo(409);
        assertThat(call("PUT", first, days.formatted("지금", "\"2999-01-10T00:00\"", "\"2999-01-09T00:00\"")).statusCode()).isEqualTo(400);
        assertThat(homePage()).contains("지금 배너 안내");
        assertThat(send(request("/admin/banner-groups", admin(), PASSWORD).header("Accept", "text/html")).body())
                .contains("~ 2999-01-09까지", ">2999-01-10<", "예정");

        // Over: its banners are off the site, and the list of banners says why.
        assertThat(call("PUT", first, days.formatted("지금", "null", "\"2026-01-01T00:00\"")).statusCode()).isEqualTo(200);
        assertThat(homePage()).doesNotContain("지금 배너 안내");
        assertThat(send(request("/admin/banners", admin(), PASSWORD).header("Accept", "text/html")).body()).contains("그룹 기간 끝남");
        long id = JsonPath.parse(next.body()).read("$.id", Long.class);
        assertThat(call("PUT", GROUPS + "/" + id, days.formatted("다음", "null", "null")).statusCode()).as("in its place at once").isEqualTo(200);
    }

    private String homePage() throws Exception {
        return send(request("/").header("Accept", "text/html")).body();
    }

    /** 복사: a group of its own, switched off in the same places, with the same banners: none is made, and what is changed is so in both. */
    @Test
    void aGroupIsCopiedWithTheSameBanners() throws Exception {
        long id = createGroup("copied", "HOME_TOP,BOARD_TOP");
        var picture = uploadPng();
        long banner = createBanner(imageBanner(id, "그림", picture, "https://example.com/a", ",\"share\":30"));
        createBanner(imageBanner(id, "끝난 배너", uploadPng(), null, ",\"endsAt\":\"2026-01-01T00:00\""));
        String copy = """
                {"name":"새 그룹","slots":["HOME_TOP","BOARD_TOP:PC"],"active":%s,"copyOf":%d}""";
        assertThat(call("POST", GROUPS, copy.formatted(true, id)).statusCode()).as("not on beside the first").isEqualTo(409);
        assertThat(call("POST", GROUPS, copy.formatted(false, 999999)).statusCode()).isEqualTo(404);
        var made = call("POST", GROUPS, copy.formatted(false, id));
        assertThat(made.statusCode()).as(made.body()).isEqualTo(201);
        var json = JsonPath.parse(made.body());
        long copyId = json.read("$.id", Long.class);
        assertThat(json.read("$.bannerCount", Long.class)).isEqualTo(2);
        assertThat(json.read("$.status", String.class)).isEqualTo("OFF");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM banners", Long.class)).as("no new ones").isEqualTo(2);
        assertThat(send(request("/admin/banners", admin(), PASSWORD).header("Accept", "text/html")).body())
                .satisfies(page -> assertThat(page.split("class=\"banner-row\"", -1)).as("a row for each banner").hasSize(3))
                .satisfies(inOrder(">그림<", ">그룹 copied<", ">첫 화면 맨 위<", ">새 그룹<", ">꺼짐<", ">100%<", ">게시 중<"))
                .contains("data-groups=\"&#39;그룹 copied&#39;, &#39;새 그룹&#39;\"");

        // Made ready, it takes the other's place, with what was changed of the banner meanwhile.
        String both = imageBanner(id, "그림", picture, null, "").replace("[" + id + "]", "[" + id + "," + copyId + "]");
        assertThat(call("PUT", BANNERS + "/" + banner, both.replace("그림 안내", "바꾼 안내")).statusCode()).isEqualTo(200);
        assertThat(call("PUT", GROUPS + "/" + copyId + "/on", "{\"on\":true}").statusCode()).isEqualTo(409);
        assertThat(call("PUT", GROUPS + "/" + id + "/on", "{\"on\":false}").statusCode()).isEqualTo(204);
        assertThat(homePage()).doesNotContain("바꾼 안내");
        assertThat(call("PUT", GROUPS + "/" + copyId + "/on", "{\"on\":true}").statusCode()).isEqualTo(204);
        assertThat(homePage()).contains("바꾼 안내");

        assertThat(call("DELETE", GROUPS + "/" + id, "").statusCode()).as("has banners").isEqualTo(409);
        assertThat(call("PUT", BANNERS + "/" + banner, imageBanner(id, "그림", picture, null, "")).statusCode()).isEqualTo(200);
        assertThat(homePage()).as("taken out of the one that shows").doesNotContain("바꾼 안내");
    }

    @Test
    void aBannerIsInAtLeastOneGroupThereIs() throws Exception {
        long id = createGroup("at_least", "HOME_TOP");
        String banner = adSenseBanner(id, "광고");
        var none = call("POST", BANNERS, banner.replace("[" + id + "]", "[]"));
        assertThat(none.statusCode()).isEqualTo(400);
        assertThat(none.body()).contains("groupIds", "배너 그룹을 하나 이상 고르세요.");
        assertThat(call("POST", BANNERS, banner.replace("[" + id + "]", "null")).statusCode()).isEqualTo(400);
        assertThat(call("POST", BANNERS, banner.replace("[" + id + "]", "[" + id + ",999999]")).statusCode()).isEqualTo(404);
        long made = createBanner(banner.replace("[" + id + "]", "[" + id + "," + id + "]"));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM banner_group_banners WHERE banner_id = ?", Long.class, made)).isEqualTo(1);
        assertThat(call("DELETE", BANNERS + "/" + made, "").statusCode()).isEqualTo(204);
        assertThat(call("DELETE", GROUPS + "/" + id, "").statusCode()).isEqualTo(204);
    }

    /** Groups in one place since before it was one group's alone are saved as they are, but not put together again. */
    @Test
    void groupsThatAlreadyShareAPlaceKeepItUntilOneIsTakenOff() throws Exception {
        createGroup("sharing_old", "HOME_TOP");
        long id = createGroup("sharing_new", "BOARD_TOP");
        putWithAnother(id, "HOME_TOP:PC");
        String other = GROUPS + "/" + id;
        assertThat(call("PUT", other, group(true, "HOME_TOP:PC", "BOARD_TOP")).statusCode()).isEqualTo(200);
        assertThat(call("PUT", other, group(true, "HOME_TOP:PC", "HOME_TOP:PHONE")).statusCode()).as("one place more").isEqualTo(409);
        assertThat(call("PUT", other, group(true, "BOARD_TOP")).statusCode()).isEqualTo(200);
        assertThat(call("PUT", other, group(true, "HOME_TOP:PC", "BOARD_TOP")).statusCode()).as("back again").isEqualTo(409);
    }

    private static String group(boolean active, String... slots) {
        return """
                {"name":"다른 그룹","slots":["%s"],"active":%s}""".formatted(String.join("\",\"", slots), active);
    }

    /** Places pressed on the home page are saved with the group: all or none. */
    @Test
    void aGroupsPlaceOnTheHomePageIsWrittenIntoTheLayout() throws Exception {
        siteSettings().set(HomeLayout.ROWS, "recent 5\npopular");
        try {
            try (var client = browser()) {
                login(client, admin(), PASSWORD);
                assertThat(get(client, "/admin/banner-groups").body()).contains("data-home-layout=\"recent 5\npopular\"");
            }
            var place = """
                    {"code":"%s","name":"첫 화면","slots":["%s"],"homePlaces":{"layout":"%s","added":[{"row":1,"side":"%s"}]}}""";
            var response = call("POST", GROUPS, place.formatted("home_place", "HOME_COLUMN", "recent 5\\npopular", "WIDE"));
            assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
            assertThat(rows()).isEqualTo("recent 5\nbanner:home_place\npopular");
            assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("target_id", HomeLayout.ROWS);

            // The page has changed since: the group is not made either.
            assertProblem(call("POST", GROUPS, place.formatted("home_late", "HOME_COLUMN", "recent 5\\npopular", "WIDE")), 409,
                    GROUPS, "그사이 첫 화면 배치가 바뀌었습니다. 화면을 새로 고친 뒤 자리를 다시 고르세요.");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM banner_groups WHERE code = 'home_late'", Long.class)).isZero();

            // A code no such group has is refused in the setting too.
            for (var line : List.of("banner:nowhere", "recent | banner:home_late")) {
                assertThat(call("PUT", "/api/admin/settings", """
                        {"settingKey":"home.rows","settingValue":"%s"}""".formatted(line)).body())
                        .contains("인 배너 그룹 중에 없는 코드입니다.");
            }

            // Moved, changed without a place, and gone from the page once it shows in another slot or is deleted.
            long id = JsonPath.parse(response.body()).read("$.id", Long.class);
            assertThat(call("PUT", GROUPS + "/" + id, """
                    {"name":"첫 화면","slots":["HOME_COLUMN","HOME_TOP"],"homePlaces":{"layout":"recent 5\\nbanner:home_place\\npopular",
                     "added":[{"row":1,"side":"LEFT"},{"row":3,"side":"WIDE"}],"removed":[{"row":1,"side":"WIDE"}]}}""").statusCode()).isEqualTo(200);
            assertThat(rows()).isEqualTo("recent 5\nbanner:home_place |\npopular\nbanner:home_place");
            assertThat(send(request("/admin/banner-groups", admin(), PASSWORD).header("Accept", "text/html")).body()).contains("PC 웹 2곳 · 모바일웹 2곳");
            assertThat(call("PUT", GROUPS + "/" + id, """
                    {"name":"첫 화면","slots":["HOME_COLUMN"],"homePlaces":{"layout":"recent 5\\nbanner:home_place |\\npopular\\nbanner:home_place",
                     "removed":[{"row":3,"side":"WIDE"}]}}""").statusCode()).isEqualTo(200);
            assertThat(rows()).isEqualTo("recent 5\nbanner:home_place |\npopular");
            assertThat(call("PUT", GROUPS + "/" + id, """
                    {"name":"첫 화면","slots":["HOME_COLUMN"]}""").statusCode()).isEqualTo(200);
            assertThat(call("PUT", GROUPS + "/" + id, place.formatted("ignored", "HOME_TOP", "", "WIDE")).statusCode()).isEqualTo(200);
            assertThat(rows()).isEqualTo("recent 5\npopular");
            assertThat(call("PUT", GROUPS + "/" + id, place.formatted("ignored", "HOME_COLUMN", "recent 5\\npopular", "WIDE"))
                    .statusCode()).isEqualTo(200);
            assertThat(rows()).isEqualTo("recent 5\nbanner:home_place\npopular");
            assertThat(call("DELETE", GROUPS + "/" + id, "").statusCode()).isEqualTo(204);
            assertThat(rows()).isEqualTo("recent 5\npopular");
            assertThat(call("POST", GROUPS, place.formatted("home_bad", "HOME_COLUMN", "", "MIDDLE")).statusCode()).isEqualTo(400);
        } finally {
            siteSettings().set(HomeLayout.ROWS, "");
        }
    }

    /** Places on computers and phones are apart in the layout too, and a line is one screen's once the group leaves the other. */
    @Test
    void aGroupHasItsOwnPlacesOnTheHomePageOnEachScreen() throws Exception {
        siteSettings().set(HomeLayout.ROWS, "recent 5\npopular");
        try {
            var made = call("POST", GROUPS, """
                    {"code":"home_each","name":"첫 화면","slots":["HOME_COLUMN","HOME_TOP:APP"],"homePlaces":{"layout":"recent 5\\npopular",
                     "added":[{"row":1,"side":"WIDE","screen":"PC"},{"row":1,"side":"WIDE","screen":"PHONE"},{"row":2,"side":"RIGHT","screen":"PC"}]}}""");
            assertThat(made.statusCode()).as(made.body()).isEqualTo(201);
            assertThat(rows()).isEqualTo("recent 5\nbanner:home_each\npopular\n| banner:home_each:pc");
            assertThat(JsonPath.<Map<String, Integer>>read(made.body(), "$.homePlaces")).isEqualTo(Map.of("PC", 2, "PHONE", 1));
            String group = GROUPS + "/" + JsonPath.parse(made.body()).read("$.id", Long.class);

            // Off the first place on computers only.
            assertThat(call("PUT", group, """
                    {"name":"첫 화면","slots":["HOME_COLUMN","HOME_TOP:APP"],"homePlaces":
                     {"layout":"recent 5\\nbanner:home_each\\npopular\\n| banner:home_each:pc","removed":[{"row":1,"side":"WIDE","screen":"PC"}]}}""")
                    .statusCode()).isEqualTo(200);
            assertThat(rows()).isEqualTo("recent 5\nbanner:home_each:phone\npopular\n| banner:home_each:pc");

            // No longer between the boxes on phones, then on neither.
            assertThat(call("PUT", group, """
                    {"name":"첫 화면","slots":["HOME_COLUMN:PC","HOME_TOP:APP"]}""").statusCode()).isEqualTo(200);
            assertThat(rows()).isEqualTo("recent 5\npopular\n| banner:home_each:pc");
            assertThat(call("PUT", group, """
                    {"name":"첫 화면","slots":["HOME_TOP:APP"]}""").statusCode()).isEqualTo(200);
            assertThat(rows()).isEqualTo("recent 5\npopular");
            assertThat(call("POST", GROUPS, """
                    {"code":"home_app","name":"앱","slots":["HOME_COLUMN"],"homePlaces":{"layout":"recent 5\\npopular",
                     "added":[{"row":1,"side":"WIDE","screen":"TV"}]}}""").statusCode()).isEqualTo(400);
        } finally {
            siteSettings().set(HomeLayout.ROWS, "");
        }
    }

    private String rows() {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, HomeLayout.ROWS);
    }

    @Test
    void onlyRealImagesAreUploadedAndServedWithALongCache() throws Exception {
        assertProblem(upload("evil.png", "<svg onload=alert(1)>".getBytes()), 400, BANNERS + "/images",
                "PNG, JPEG, GIF, WebP 이미지만 올릴 수 있습니다.");
        assertProblem(upload("page.html", "<html><script>alert(1)</script>".getBytes()), 400, BANNERS + "/images",
                "PNG, JPEG, GIF, WebP 이미지만 올릴 수 있습니다.");
        assertThat(upload("empty.png", new byte[0]).statusCode()).isEqualTo(400);
        var large = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(PNG, 0, large, 0, PNG.length);
        assertProblem(upload("large.png", large), 400, BANNERS + "/images", "이미지는 2048KB 이하여야 합니다.");

        var response = upload("../../../etc/passwd.png", PNG);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        String name = JsonPath.parse(response.body()).read("$.imageFile", String.class);
        assertThat(name).matches("[0-9a-f]{32}\\.png");
        String url = JsonPath.parse(response.body()).read("$.url", String.class);
        assertThat(url).isEqualTo("/site-images/" + name);

        var served = image(url);
        assertThat(served.statusCode()).isEqualTo(200);
        assertThat(served.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValue("image/png");
        assertThat(served.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValueSatisfying(value ->
                assertThat(value).contains("max-age=31536000", "immutable"));
        assertThat(served.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(image("/site-images/" + "0".repeat(32) + ".png").statusCode()).isEqualTo(404);
        assertThat(image("/site-images/passwd").statusCode()).isEqualTo(404);
        assertThat(image("/site-images/..%2Fapplication.yml").statusCode()).isIn(400, 404);
    }

    @Test
    void bannersAreValidatedSavedAndAuditedAndTheirImagesGoWithThem() throws Exception {
        long group = createGroup("admin_main", "HOME_TOP");
        String first = uploadPng();

        assertProblem(call("POST", BANNERS, imageBanner(group, "링크", first, "javascript:alert(1)", "")), 400, BANNERS,
                "링크 주소를 https://www.example.com처럼 적어 주세요.");
        assertProblem(call("POST", BANNERS, imageBanner(group, "이미지", "", null, "").replace("\"imageFile\":\"\",", "")),
                400, BANNERS, "배너 이미지를 올려 주세요.");
        assertThat(call("POST", BANNERS, imageBanner(group, "남의 파일", "../secret.png", null, "")).statusCode()).isEqualTo(400);
        assertProblem(call("POST", BANNERS, imageBanner(group, "기간", first, null,
                ",\"startsAt\":\"2026-12-10T00:00\",\"endsAt\":\"2026-12-01T00:00\"")), 400, BANNERS,
                "끝나는 때는 시작하는 때보다 뒤여야 합니다.");
        assertThat(call("POST", BANNERS, adSenseBanner(group, "광고").replace("ca-pub-1234567890123456",
                "<script>")).statusCode()).isEqualTo(400);
        assertThat(call("POST", BANNERS, adSenseBanner(group, "광고").replace("9876543210", "1\" onload=\"x"))
                .statusCode()).isEqualTo(400);
        assertThat(call("POST", BANNERS, imageBanner(999_999, "그룹 없음", first, null, "")).statusCode()).isEqualTo(404);

        var created = call("POST", BANNERS, imageBanner(group, "겨울 이벤트", first, "https://example.com/winter",
                ",\"device\":\"PC\",\"startsAt\":\"2026-01-01T09:00\""));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var json = JsonPath.parse(created.body());
        long id = json.read("$.id", Long.class);
        assertThat(json.read("$.status", String.class)).isEqualTo("LIVE");
        assertThat(json.read("$.share", Integer.class)).as("not given: an even share").isEqualTo(50);
        for (int share : new int[]{0, 101}) {
            assertThat(call("PUT", BANNERS + "/" + id, imageBanner(group, "비율", first, null, ",\"share\":" + share)).statusCode()).isEqualTo(400);
        }
        assertThat(json.read("$.startsAtInput", String.class)).isEqualTo("2026-01-01T09:00");
        assertThat(json.read("$.deviceLabel", String.class)).isNotBlank();
        assertThat(lastAudit("BANNER_CREATE")).containsEntry("target_id", String.valueOf(id))
                .containsEntry("detail", "username=banner-admin, type=IMAGE");

        // Switching to AdSense clears the image fields and removes the file.
        var switched = call("PUT", BANNERS + "/" + id, adSenseBanner(group, "겨울 광고"));
        assertThat(switched.statusCode()).as(switched.body()).isEqualTo(200);
        assertThat(JsonPath.parse(switched.body()).read("$.imageFile", String.class)).isNull();
        assertThat(jdbcTemplate.queryForMap("SELECT image_file, image_alt, link_url FROM banners WHERE id = ?", id))
                .containsEntry("image_file", null).containsEntry("image_alt", null).containsEntry("link_url", null);
        assertThat(image("/site-images/" + first).statusCode()).isEqualTo(404);
        assertThat(lastAudit("BANNER_UPDATE")).containsEntry("detail", "username=banner-admin, type=ADSENSE");

        String second = uploadPng();
        String third = uploadPng();
        assertThat(call("PUT", BANNERS + "/" + id, imageBanner(group, "봄", second, null, "")).statusCode()).isEqualTo(200);
        assertThat(call("PUT", BANNERS + "/" + id, imageBanner(group, "봄", third, null, "")).statusCode()).isEqualTo(200);
        assertThat(image("/site-images/" + second).statusCode()).isEqualTo(404);
        assertThat(image("/site-images/" + third).statusCode()).isEqualTo(200);

        jdbcTemplate.update("INSERT INTO banner_daily_stats (banner_id, stat_date, slot, impressions, clicks) VALUES (?, DATE '2026-12-01', 'HOME_TOP', 5, 1)", id);
        assertThat(call("DELETE", BANNERS + "/" + id, "").statusCode()).isEqualTo(204);
        assertThat(lastAudit("BANNER_DELETE")).containsEntry("target_id", String.valueOf(id));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM banner_daily_stats WHERE banner_id = ?", Integer.class, id))
                .as("the counts stay").isEqualTo(1);
        assertThat(image("/site-images/" + third).statusCode()).isEqualTo(404);
        assertThat(call("DELETE", BANNERS + "/" + id, "").statusCode()).isEqualTo(404);
    }

    /** The list's switch turns a banner on and off by itself, and the list says how many banners stand where. */
    @Test
    void aBannerIsSwitchedOnAndOffInTheList() throws Exception {
        long group = createGroup("switch_list", "HOME_TOP");
        long banner = createBanner(imageBanner(group, "켜고 끄는 배너", uploadPng(), "https://www.example.com/sale?from=home", ""));
        createBanner(imageBanner(group, "끝난 배너", uploadPng(), null, ",\"active\":false,\"endsAt\":\"2026-01-01T00:00\""));
        assertThat(list()).contains("켜고 끄는 배너 사이트에 보이기", ">www.example.com/sale?from=home<", "title=\"https://www.example.com/sale?from=home\"")
                .as("past its end whether it is on or not, so it has no switch").doesNotContain("끝난 배너 사이트에 보이기");
        assertThat(counted()).containsExactly("LIVE 1", "SCHEDULED 0", "ENDED 1", "OFF 0");

        int before = switchesAudited();
        for (int again = 0; again < 2; again++) {
            assertThat(turn(banner, "false")).isEqualTo(204);
        }
        assertThat(switchesAudited() - before).as("once: it was off already").isEqualTo(1);
        assertThat(lastAudit("BANNER_UPDATE")).containsEntry("target_id", String.valueOf(banner))
                .containsEntry("detail", "username=banner-admin, active=false");
        assertThat(send(htmlRequest("/")).body()).doesNotContain("켜고 끄는 배너");
        assertThat(counted()).containsExactly("LIVE 0", "SCHEDULED 0", "ENDED 1", "OFF 1");

        assertThat(turn(banner, "true")).isEqualTo(204);
        assertThat(send(htmlRequest("/")).body()).contains("켜고 끄는 배너 안내");
        assertThat(turn(banner, "null")).isEqualTo(400);
        assertThat(turn(999_999, "true")).isEqualTo(404);
    }

    private int turn(long id, String on) throws Exception {
        return call("PUT", BANNERS + "/" + id + "/on", "{\"on\":" + on + "}").statusCode();
    }

    private int switchesAudited() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE action = 'BANNER_UPDATE' AND detail LIKE '%active=%'", Integer.class);
    }

    private String list() throws Exception {
        return send(request("/admin/banners", admin(), PASSWORD).header("Accept", "text/html")).body();
    }

    /** The buttons over the list: each state with how many banners stand so. */
    private List<String> counted() throws Exception {
        return java.util.regex.Pattern.compile("data-show=\"([A-Z]+)\".*?<small>(\\d+)<", java.util.regex.Pattern.DOTALL)
                .matcher(list()).results().map(found -> found.group(1) + " " + found.group(2)).toList();
    }

    /** The list's switch: every banner of the group leaves the site with it and comes back with it. */
    @Test
    void aGroupIsSwitchedOnAndOffInTheList() throws Exception {
        long group = createGroup("switch_group", "HOME_TOP,BOARD_TOP");
        var image = uploadPng();
        createBanner(imageBanner(group, "묶음 배너", image, null, ""));
        assertThat(send(htmlRequest("/")).body()).contains(image);
        long audited = groupSwitchesAudited();

        assertThat(turnGroup(group, "false")).isEqualTo(204);
        assertThat(turnGroup(group, "false")).as("so already: not audited again").isEqualTo(204);
        assertThat(groupSwitchesAudited()).isEqualTo(audited + 1);
        assertThat(send(htmlRequest("/")).body()).doesNotContain(image);
        assertThat(jdbcTemplate.queryForObject("SELECT count(DISTINCT slot) FROM banner_group_slots WHERE banner_group_id = ?", Long.class, group))
                .as("its places stay").isEqualTo(2);

        assertThat(turnGroup(group, "true")).isEqualTo(204);
        assertThat(send(htmlRequest("/")).body()).contains(image);
        assertThat(turnGroup(group, "null")).isEqualTo(400);
        assertThat(turnGroup(999_999, "true")).isEqualTo(404);
    }

    /** What the list's 미리보기 shows: the banners that are running, also of a group that is off. */
    @Test
    void aGroupsRunningBannersAreGivenForItsPreview() throws Exception {
        long group = createGroup("look_group", "HOME_TOP");
        var image = uploadPng();
        createBanner(imageBanner(group, "지금 배너", image, null, ""));
        long off = createBanner(imageBanner(group, "끈 배너", uploadPng(), null, ""));
        assertThat(call("PUT", BANNERS + "/" + off + "/on", "{\"on\":false}").statusCode()).isEqualTo(204);
        turnGroup(group, "false");
        var given = JsonPath.parse(call("GET", GROUPS + "/" + group + "/banners", "").body());
        assertThat(given.read("$[*].name", List.class)).isEqualTo(List.of("지금 배너"));
        assertThat(given.read("$[0].imageUrl", String.class)).startsWith("/site-images/");
        assertThat(given.read("$[0].inApp", Boolean.class)).isTrue();
        assertThat(given.read("$[0].paid", Boolean.class)).isFalse();
        assertThat(call("GET", GROUPS + "/999999/banners", "").statusCode()).isEqualTo(404);
    }

    private int turnGroup(long id, String on) throws Exception {
        return call("PUT", GROUPS + "/" + id + "/on", "{\"on\":" + on + "}").statusCode();
    }

    private long groupSwitchesAudited() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE action = 'BANNER_GROUP_UPDATE' AND detail LIKE '%active=%'", Long.class);
    }

    @Test
    void imagesUploadedButNeverSavedAreRemovedAfterADay() throws Exception {
        long group = createGroup("admin_cleanup", "HOME_TOP");
        String saved = uploadPng(noise(300, 60));
        String unsaved = uploadPng(noise(300, 60));
        // A popup editor image in the same folder, not yet linked to a popup: the popups' own cleanup decides.
        String popupImage = uploadPng();
        jdbcTemplate.update("INSERT INTO popup_images (stored_name, image_width, image_height, created_at) VALUES (?, 1, 1, ?)",
                popupImage, java.sql.Timestamp.from(Instant.now()));
        assertThat(call("POST", BANNERS, imageBanner(group, "정리 배너", saved, null, "")).statusCode()).isEqualTo(201);

        // Not a day old yet: both stay.
        imageCleanup.run();
        assertThat(image("/site-images/" + unsaved).statusCode()).isEqualTo(200);

        // Other test classes leave images in the folder too, so no limit here (FileCleanupGuardTest has it).
        new BannerImageCleanup(images, uses, new FileCleanupGuard(100, null))
                .removeUnusedWrittenBefore(Instant.now().plusSeconds(60));
        for (var type : new String[] {".png", ".webp"}) {
            assertThat(image("/site-images/" + unsaved.replace(".png", type)).statusCode()).as(type).isEqualTo(404);
            assertThat(image("/site-images/" + saved.replace(".png", type)).statusCode()).as(type).isEqualTo(200);
        }
        assertThat(image("/site-images/" + popupImage).statusCode()).isEqualTo(200);
        jdbcTemplate.update("DELETE FROM popup_images WHERE stored_name = ?", popupImage);
    }

    @Test
    void theStatisticsIntervalIsCheckedSavedAndAudited() throws Exception {
        String path = BANNERS + "/settings";
        assertThat(call("PUT", path, "{\"flushSeconds\":4}").statusCode()).isEqualTo(400);
        assertThat(call("PUT", path, "{\"flushSeconds\":3601}").statusCode()).isEqualTo(400);
        assertThat(call("PUT", path, "{}").statusCode()).isEqualTo(400);
        try {
            var saved = call("PUT", path, "{\"flushSeconds\":15}");
            assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
            assertThat(JsonPath.parse(saved.body()).read("$.flushSeconds", Integer.class)).isEqualTo(15);
            assertThat(settings.flushSeconds()).isEqualTo(15);
            var audit = lastAudit("SITE_SETTING_UPDATE");
            assertThat(audit.get("target_id")).isEqualTo(BannerSettings.FLUSH_KEY);
            assertThat(String.valueOf(audit.get("detail"))).doesNotContain("15");
        } finally {
            call("PUT", path, "{\"flushSeconds\":60}");
        }
    }

    @Test
    void theAdminPagesOpenBeforeAnythingIsSetUp() throws Exception {
        try (var client = browser()) {
            login(client, admin(), PASSWORD);
            assertThat(get(client, "/admin/banner-groups").statusCode()).isEqualTo(200);
            var banners = get(client, "/admin/banners");
            assertThat(banners.statusCode()).isEqualTo(200);
            assertThat(banners.body()).contains("배너 그룹을 먼저 만든 뒤 배너를 등록하세요.");
            createGroup("empty_main", "HOME_TOP");
            assertThat(get(client, "/admin/banners").body()).contains("등록된 배너가 없습니다. 배너 등록 버튼으로 추가하세요.");
            assertThat(get(client, "/admin/banner-stats").body()).contains("등록된 배너가 없습니다.");
        }
    }

    /** The groups and banners follow the slots as 배너 위치 관리 lists them, not their names. */
    @Test
    void theListsAreInTheOrderOfTheSlots() throws Exception {
        for (var slot : List.of("BOARD_TOP", "SIDEBAR_BOTTOM", "HOME_TOP")) {
            createBanner(adSenseBanner(createGroup("order_" + slot.toLowerCase(), slot), "광고 " + slot));
        }
        try (var client = browser()) {
            login(client, admin(), PASSWORD);
            assertThat(get(client, "/admin/banner-groups").body())
                    .satisfies(inOrder(">그룹 order_home_top<", ">그룹 order_sidebar_bottom<", ">그룹 order_board_top<"));
            assertThat(get(client, "/admin/banners").body())
                    .satisfies(inOrder(">광고 HOME_TOP<", ">광고 SIDEBAR_BOTTOM<", ">광고 BOARD_TOP<"));
        }
    }

    @Test
    void aBannerMovedToAnotherGroupLeavesItsPastCountsWithTheOldOne() throws Exception {
        long before = createGroup("moved_from", "HOME_TOP");
        long after = createGroup("moved_to", "BOARD_TOP");
        String file = uploadPng();
        long banner = createBanner(imageBanner(before, "옮긴 배너", file, "https://example.com/", ""));
        var today = LocalDate.now(storageTimeZone.zone());
        counter.flush();
        var given = send(request("/go/seen?i=" + banner).header("X-App-Platform", "android").POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(send(request("/go/seen?i=" + banner).header("X-App-Platform", "android").header("X-Daily-Mark",
                given.headers().firstValue("X-Daily-Mark").orElseThrow()).POST(HttpRequest.BodyPublishers.noBody())).statusCode()).isEqualTo(204);
        counter.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT group_name FROM banner_daily_stats WHERE banner_id = ?", String.class, banner))
                .isEqualTo("그룹 moved_from");
        jdbcTemplate.update("UPDATE banner_daily_stats SET stat_date = ?, impressions = 70", java.sql.Date.valueOf(today.minusDays(1)));

        assertThat(call("PUT", BANNERS + "/" + banner, imageBanner(after, "옮긴 배너", file, "https://example.com/", "")).statusCode()).isEqualTo(200);
        jdbcTemplate.update("INSERT INTO banner_daily_stats (banner_id, stat_date, slot, impressions, clicks, banner_group_id, group_name) "
                + "VALUES (?, ?, 'BOARD_TOP', 8, 2, ?, '그룹 moved_to')", banner, java.sql.Date.valueOf(today), after);
        // The old group goes by its new name, and stays in the statistics once deleted.
        assertThat(call("PUT", GROUPS + "/" + before, """
                {"name":"옛 그룹","slots":["HOME_TOP"],"active":true}""").statusCode()).isEqualTo(200);
        assertThat(call("DELETE", GROUPS + "/" + before, "").statusCode()).isEqualTo(204);

        var all = statistics.stats(null, null, null, null);
        assertThat(all.banners()).extracting(BannerStatsRow::groupName, BannerStatsRow::moved, BannerStatsRow::impressions)
                .containsExactly(tuple("그룹 moved_to", false, 8L), tuple("옛 그룹", true, 70L));
        assertThat(all.total().impressions()).isEqualTo(78);
        assertThat(statistics.stats(null, null, "옛 그룹", null).total().impressions()).isEqualTo(70);
        assertThat(statistics.one(banner, null, null, null).orElseThrow().days()).as("by itself: both groups together, from its first day")
                .extracting(ItemDayStats::impressions).containsExactly(8L, 70L);
        assertThat(send(request("/admin/banner-stats", admin(), PASSWORD).header("Accept", "text/html")).body())
                .contains("옛 그룹", "옮기기 전");
    }

    /** What an advertiser asks for: their banner by itself, on all the days it has been on the site, not the last 30. */
    @Test
    void aBannersStatisticsOpenWithAllTheDaysItWasShown() throws Exception {
        long group = createGroup("whole_period", "HOME_TOP");
        var today = LocalDate.now(storageTimeZone.zone());
        String file = uploadPng();
        long ended = createBanner(imageBanner(group, "끝난 광고", file, "https://example.com/",
                ",\"startsAt\":\"%sT00:00\",\"endsAt\":\"%sT00:00\"".formatted(today.minusDays(60), today.minusDays(39))));
        long booked = createBanner(imageBanner(group, "예약한 광고", file, null, ",\"startsAt\":\"%sT00:00\"".formatted(today.plusDays(9))));
        jdbcTemplate.update("UPDATE banners SET created_at = ? WHERE id = ?", java.sql.Timestamp.valueOf(today.minusDays(70).atStartOfDay()), ended);
        String insert = "INSERT INTO banner_daily_stats (banner_id, stat_date, slot, impressions, clicks) VALUES (?, ?, 'HOME_TOP', ?, ?)";
        jdbcTemplate.update(insert, ended, java.sql.Date.valueOf(today.minusDays(60)), 100, 3);
        jdbcTemplate.update(insert, ended, java.sql.Date.valueOf(today.minusDays(41)), 200, 5);

        try (var client = browser()) {
            login(client, admin(), PASSWORD);
            String address = "/admin/banner-stats?banner=" + ended;
            assertThat(get(client, "/admin/banners").body()).contains("href=\"" + address + "\"");
            var one = get(client, address).body();
            assertThat(one).contains("끝난 광고", "/site-images/" + file, "2.67%", ">300<", ">8<",
                            "첫 화면 맨 위 · " + today.minusDays(60) + " ~ " + today.minusDays(40) + " (광고가 나간 기간 전체)")
                    .satisfies(inOrder(">" + today.minusDays(40) + "<", ">" + today.minusDays(60) + "<"));
            assertThat(one.split("class=\"daily-row\"", -1)).as("the 21 days, those without counts too").hasSize(1 + 21);
            assertThat(get(client, "/admin/banner-stats?banner=" + booked).body()).contains("예약한 광고", "아직 사이트에 나온 적이 없습니다.")
                    .doesNotContain("class=\"daily-row\"");
            // Looking for others from there leaves it, and so does one that never was.
            for (var others : List.of(address + "&q=" + java.net.URLEncoder.encode("예약", java.nio.charset.StandardCharsets.UTF_8), "/admin/banner-stats?banner=999999")) {
                assertThat(get(client, others).body()).contains("id=\"banner-totals\"", ">예약한 광고<").doesNotContain("id=\"item-name\"");
            }
        }
    }

    /** One that shows in several places: how each does, side by side by day, or the days of one. */
    @Test
    void aBannersStatisticsTellItsPlacesApart() throws Exception {
        long group = createGroup("stats_places", "HOME_TOP,BOARD_TOP");
        long banner = createBanner(imageBanner(group, "두 곳 광고", uploadPng(), "https://example.com/", ""));
        String insert = "INSERT INTO banner_daily_stats (banner_id, stat_date, slot, impressions, clicks) VALUES (?, ?, ?, ?, ?)";
        jdbcTemplate.update(insert, banner, java.sql.Date.valueOf("2026-11-01"), "HOME_TOP", 1000, 20);
        jdbcTemplate.update(insert, banner, java.sql.Date.valueOf("2026-11-01"), "BOARD_TOP", 400, 6);
        jdbcTemplate.update(insert, banner, java.sql.Date.valueOf("2026-11-02"), "BOARD_TOP", 100, 4);
        var from = LocalDate.of(2026, 11, 1);
        var one = statistics.one(banner, from, from.plusDays(1), "NOWHERE").orElseThrow();
        assertThat(one.total().impressions()).isEqualTo(1500);
        assertThat(one.places()).extracting(ItemPlaceStats::label, place -> place.total().impressions(), place -> place.total().clicks())
                .containsExactly(tuple("첫 화면 맨 위", 1000L, 20L), tuple("게시판 목록 맨 위", 500L, 10L));
        assertThat(one.days()).extracting(ItemDayStats::impressions).containsExactly(100L, 1400L);
        assertThat(one.days().getFirst().places()).extracting(ItemDayStats::impressions).containsExactly(0L, 100L);

        try (var client = browser()) {
            login(client, admin(), PASSWORD);
            String address = "/admin/banner-stats?banner=" + banner;
            String days = "&from=2026-11-01&to=2026-11-02";
            var all = get(client, address + days).body();
            assertThat(all).contains("첫 화면 맨 위 외 1곳", "id=\"places\"", ">1,000 / 20<", ">500 / 10<", ">1,500 / 30<", ">0 / 0<", "2.00%")
                    .contains("place=BOARD_TOP&amp;from=2026-11-01&amp;to=2026-11-02").doesNotContain("모든 위치 보기");
            var board = get(client, address + "&place=BOARD_TOP" + days).body();
            assertThat(board).contains("날짜별 · 게시판 목록 맨 위", "모든 위치 보기", ">1,500<", ">400<", ">100<", "1.50%")
                    .doesNotContain("1,000 / 20", ">1,400<");

            // In one place only, and counted nowhere else: nothing to tell apart. Counts whose place is not known are told so.
            long single = createBanner(imageBanner(createGroup("stats_single", "COMMENTS_BOTTOM"), "한 곳 광고", uploadPng(), null, ""));
            jdbcTemplate.update(insert, single, java.sql.Date.valueOf("2026-11-01"), "COMMENTS_BOTTOM", 7, 0);
            assertThat(get(client, "/admin/banner-stats?banner=" + single + days).body()).doesNotContain("id=\"places\"").contains("<meter");
            jdbcTemplate.update(insert, single, java.sql.Date.valueOf("2026-11-01"), "", 5, 0);
            assertThat(get(client, "/admin/banner-stats?banner=" + single + days).body())
                    .satisfies(inOrder("id=\"places\"", ">글 보기 댓글 아래<", ">알 수 없는 위치<"));
        }
    }

    @Test
    void theAdminPagesListBannersAndTheStatisticsPageShowsTotalsAndDays() throws Exception {
        long group = createGroup("stats_main", "HOME_TOP");
        long image = createBanner(imageBanner(group, "통계 배너", uploadPng(), "https://example.com/", ""));
        long ads = createBanner(adSenseBanner(group, "통계 광고"));
        String insert = "INSERT INTO banner_daily_stats (banner_id, stat_date, slot, impressions, clicks) VALUES (?, ?, 'HOME_TOP', ?, ?)";
        jdbcTemplate.update(insert, image, java.sql.Date.valueOf("2026-11-01"), 1000, 25);
        jdbcTemplate.update(insert, image, java.sql.Date.valueOf("2026-11-03"), 200, 3);
        jdbcTemplate.update(insert, ads, java.sql.Date.valueOf("2026-11-02"), 300, 0);
        jdbcTemplate.update(insert, image, java.sql.Date.valueOf("2026-10-01"), 99, 99);

        try (var client = browser()) {
            login(client, admin(), PASSWORD);
            var list = get(client, "/admin/banners");
            assertThat(list.statusCode()).isEqualTo(200);
            assertThat(list.body()).contains("통계 배너", "통계 광고", "그룹 stats_main", "게시 중", "name=\"flushSeconds\"");
            assertThat(get(client, "/admin/banner-groups").body()).contains("stats_main", "첫 화면 맨 위")
                    .satisfies(inOrder("id=\"group-name\"", "id=\"group-description\"", "id=\"group-on\"", "id=\"group-slots\""));

            var stats = get(client, "/admin/banner-stats?from=2026-11-01&to=2026-11-03");
            assertThat(stats.statusCode()).isEqualTo(200);
            assertThat(stats.body()).contains("통계 배너", "1,200", "2.33%", "통계 광고", "300", "0.00%")
                    .contains("1,500", "28", "1.87%").doesNotContain("1,299");

            var one = get(client, "/admin/banner-stats?from=2026-11-01&to=2026-11-03&banner=" + image);
            assertThat(one.body()).contains("id=\"item-name\"", "통계 배너", "첫 화면 맨 위 · 2026-11-01 ~ 2026-11-03<", "1,200", "2.33%", "2.50%", "1.50%")
                    .satisfies(inOrder(">2026-11-03<", ">2026-11-02<", ">2026-11-01<")).contains("<meter")
                    .doesNotContain("통계 광고", "1,500", "다시 보지 않기");

            // Swapped dates are put in order; a missing period is the last 30 days.
            assertThat(get(client, "/admin/banner-stats?from=2026-11-03&to=2026-11-01").body()).contains("1,200");
            assertThat(get(client, "/admin/banner-stats").body()).contains("배너 이름을 누르면 그 배너만 봅니다.")
                    .doesNotContain(" 삭제</span>");

            // A deleted banner follows the others with its day of deletion, still in the total, even without its group.
            assertThat(call("DELETE", BANNERS + "/" + image, "").statusCode()).isEqualTo(204);
            assertThat(get(client, "/admin/banner-stats?from=2026-11-01&to=2026-11-03").body()).contains("1,200", "1,500", "1.87%", "그룹 stats_main")
                    .satisfies(inOrder(">통계 광고<", ">통계 배너<", " 삭제</span>"));
            assertThat(get(client, "/admin/banner-stats?from=2026-11-01&to=2026-11-03&banner=" + image).body())
                    .contains("통계 배너", " 삭제</span>", "그룹 stats_main · 2026-11-01 ~ 2026-11-03<", "1,200", "2.50%");
            assertThat(call("DELETE", BANNERS + "/" + ads, "").statusCode()).isEqualTo(204);
            assertThat(call("DELETE", "/api/admin/banner-groups/" + group, "").statusCode()).isEqualTo(204);
            assertThat(get(client, "/admin/banner-stats?from=2026-11-01&to=2026-11-03").body())
                    .contains(">통계 배너<", ">통계 광고<", "그룹 stats_main", "1,500");
            // Searched by part of the name and by group, deleted ones too; the total is of the banners found.
            String period = "/admin/banner-stats?from=2026-11-01&to=2026-11-03";
            assertThat(get(client, period + "&q=" + java.net.URLEncoder.encode(" 배너 ", java.nio.charset.StandardCharsets.UTF_8)).body()).contains(">통계 배너<", "1,200", "value=\"배너\"")
                    .doesNotContain(">통계 광고<", "1,500");
            assertThat(get(client, period + "&group=" + java.net.URLEncoder.encode("그룹 stats_main", java.nio.charset.StandardCharsets.UTF_8)).body())
                    .contains(">통계 배너<", ">통계 광고<", "selected=\"selected\">그룹 stats_main</option>");
            assertThat(get(client, period + "&group=nowhere").body()).contains("찾은 배너가 없습니다.").doesNotContain(">통계 배너<");
            assertThat(get(client, "/admin/banner-stats?from=2026-09-01&to=2026-09-03").body())
                    .as("no counts in the period").contains("등록된 배너가 없습니다.").doesNotContain("통계 배너");
        }
    }
}
