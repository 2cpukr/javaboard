package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.service.attendance.AttendanceSettings;
import com.javaboard.service.board.home.SiteMenu;
import com.javaboard.support.SqlLog;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 내 게시판 (MyBoards): the star of a board, the shapes of the menu on a wide screen, the row of names on a phone, the tab of
 * 마이페이지 with a switch for everything in the menu and the app's addresses, which share one list. Usernames start with "mb-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MyBoardTest extends BoardWebTest {

    private static final String ME = "/my/boards";
    private static final String APP = "/api/v1/me/boards";
    private static final String MENU = "/api/v1/me/menu";

    private final List<Board> many = new ArrayList<>();
    private BoardGroup group;

    @BeforeAll
    void seed() {
        members(Map.of("mb-star", "별누른회원", "mb-menu", "메뉴모양회원", "mb-full", "열개회원", "mb-order", "순서회원",
                "mb-app", "앱별회원", "mb-count", "조회수별회원", "mb-shut", "닫힌별회원", "mb-switch", "스위치회원", "mb-all", "앱메뉴회원"));
        group = openGroup("mb_group", "별 그룹");
        board(group, "mb_one", "별 하나", true);
        board(group, "mb_two", "별 둘", true);
        board(group, "mb_three", "별 셋", true);
        for (int i = 1; i <= 21; i++) {
            many.add(board(group, "mb_many" + i, "별 여럿" + i, true));
        }
    }

    private HttpResponse<String> star(HttpClient client, String code, boolean mine) throws Exception {
        return submitForm(client, "/boards/" + code, "/boards/" + code + "/my-board", mine ? Map.of("mine", "true") : Map.of());
    }

    private static String part(String page, String from, String to) {
        int at = page.indexOf(from);
        return at < 0 ? "" : page.substring(at, page.indexOf(to, at));
    }

    private static String mine(String page) {
        return part(page, "id=\"my-boards\"", "</ul>");
    }

    private String phone(HttpClient client, String path) throws Exception {
        var request = htmlRequest(path).header("User-Agent", "Mozilla/5.0 (Linux; Android 14; SM-S921N) Mobile Safari/537.36").GET().build();
        return part(client.send(request, HttpResponse.BodyHandlers.ofString()).body(), "id=\"board-strip\"", "</nav>");
    }

    @Test
    void theStarPutsTheBoardOverTheMenuAndTakesItOut() throws Exception {
        assertThat(page(browser(), "/boards/mb_one")).as("a visitor has none").doesNotContain("my-board-star");
        var client = member("mb-star");
        assertThat(page(client, "/boards/mb_one")).contains("내 게시판에 넣기").doesNotContain("id=\"my-boards\"")
                .as("the star comes after the number of posts").satisfies(inOrder("class=\"board-total", "class=\"my-board-star list-tool"));

        assertThat(location(submitForm(client, "/boards/mb_two", "/boards/mb_two/my-board",
                Map.of("mine", "true", "page", "2", "photos", "true")))).as("back to the same list").startsWith("/boards/mb_two?")
                .contains("page=2").contains("photos=true");
        star(client, "mb_two", true);
        star(client, "mb_one", true);
        var page = page(client, "/boards/mb_one");
        assertThat(page).contains("내 게시판에서 빼기").contains("aria-pressed=\"true\"");
        assertThat(mine(page)).satisfies(inOrder("별 둘", "별 하나")).doesNotContain("별 셋").contains("aria-current=\"page\"");
        assertThat(page.substring(page.indexOf("id=\"my-boards\""))).as("the menu below stays").contains("별 셋");

        star(client, "mb_two", false);
        assertThat(mine(page(client, "/"))).contains("별 하나").doesNotContain("별 둘");
    }

    @Test
    void aPhoneRowHoldsOnlyThemAndTheBoardOneIsIn() throws Exception {
        var client = member("mb-menu");
        assertThat(phone(client, "/")).as("every board until one is picked").contains("별 하나").contains("별 셋");
        star(client, "mb_three", true);
        assertThat(phone(client, "/")).contains("최근").contains("별 셋").doesNotContain("별 하나").doesNotContain("별 둘");
        assertThat(phone(client, "/boards/mb_two")).satisfies(inOrder("별 셋", "별 둘")).doesNotContain("별 하나");

        assertThat(page(client, ME)).containsPattern("id=\"my-shape-top\"[^>]* checked=\"checked\"");
        assertThat(page(client, "/")).doesNotContain("id=\"all-boards\"").doesNotContain("id=\"my-boards-row\"");
        submitForm(client, ME, "/my/boards-shape", Map.of("shape", "FOLD"));
        assertThat(page(client, "/")).contains("id=\"my-boards\"").contains("id=\"all-boards\"").doesNotContain("id=\"my-boards-row\"");
        submitForm(client, ME, "/my/boards-shape", Map.of("shape", "ROW"));
        assertThat(page(client, "/")).doesNotContain("id=\"my-boards\"").doesNotContain("id=\"all-boards\"")
                .satisfies(page -> assertThat(part(page, "id=\"my-boards-row\"", "</nav>")).contains("별 셋", "href=\"/my/boards\""));
        assertThat(submitForm(client, ME, "/my/boards-shape", Map.of("shape", "NONE")).statusCode()).isEqualTo(400);
    }

    @Test
    void theOneTooManyIsRefusedAndABoardNotSeenAnyMoreGivesWay() throws Exception {
        var client = member("mb-full");
        for (var board : many.subList(0, 20)) {
            star(client, board.getCode(), true);
        }
        var last = many.get(20);
        assertThat(location(star(client, last.getCode(), true))).startsWith("/boards/" + last.getCode());
        assertThat(page(client, "/boards/" + last.getCode())).contains("내 게시판은 20개까지 넣을 수 있습니다.").contains("내 게시판에 넣기");
        submitForm(client, ME, change("mb_many21", "on"), Map.of());
        assertThat(page(client, ME)).as("the switches say it too").contains("내 게시판은 20개까지 넣을 수 있습니다.");
        assertThat(mine(page(client, "/"))).doesNotContain(last.getName() + "<");

        var closed = many.get(19);
        jdbcTemplate.update("UPDATE boards SET is_active = FALSE WHERE id = ?", closed.getId());
        assertThat(mine(page(client, "/"))).contains("별 여럿19").doesNotContain("별 여럿20");
        star(client, last.getCode(), true);
        assertThat(mine(page(client, "/"))).contains("별 여럿21");
    }

    @Test
    void theOrderChangesOnMyPage() throws Exception {
        var client = member("mb-order");
        assertThat(page(client, ME)).as("nothing to arrange yet").contains("메뉴에서 켜거나 게시판의 별을 누르면 모입니다.").doesNotContain("my-order-name");
        for (var code : List.of("mb_one", "mb_two", "mb_three")) {
            star(client, code, true);
        }
        assertThat(location(submitForm(client, ME, change("mb_three", "up"), Map.of()))).isEqualTo(ME);
        assertThat(page(client, ME)).contains("class=\"my-order-name\" href=\"/boards/mb_three\"");
        assertThat(page(client, "/my/profile")).as("no row of its own there").doesNotContain("메뉴 모양");
        assertThat(mine(page(client, "/"))).satisfies(inOrder("별 하나", "별 셋", "별 둘"));
        submitForm(client, ME, change("mb_one", "down"), Map.of());
        submitForm(client, ME, change("mb_three", "up"), Map.of());
        assertThat(mine(page(client, "/"))).as("the first goes no higher").satisfies(inOrder("별 셋", "별 하나", "별 둘"));
        submitForm(client, ME, change("mb_one", "off"), Map.of());
        assertThat(mine(page(client, "/"))).satisfies(inOrder("별 셋", "별 둘")).doesNotContain("별 하나");
        assertThat(submitForm(client, ME, change("mb_one", "away"), Map.of()).statusCode()).isEqualTo(404);
    }

    private String change(String code, String change) {
        return ME + "/" + jdbcTemplate.queryForObject("SELECT id FROM boards WHERE code = ?", Long.class, code) + "/" + change;
    }

    private static String switchOf(String page, String name) {
        var found = Pattern.compile("role=\"switch\"\\s+aria-checked=\"(\\w+)\" aria-label=\"" + name + "\"").matcher(page);
        return found.find() ? found.group(1) : "";
    }

    /** Everything in the menu and the icons over it has a switch; what is off stays where it was. */
    @Test
    void everythingInTheMenuCanBeSwitchedOn() throws Exception {
        siteSettings().put(SiteMenu.KEY, "mb_one\n# 모음\nmb_two\n자료실 | https://example.com/files");
        try {
            var client = member("mb-switch");
            var tab = page(client, ME);
            assertThat(tab).satisfies(inOrder("aria-label=\"바로가기\"", "aria-label=\"출석체크\"", "aria-label=\"별 하나\"", "aria-label=\"모음\"",
                    "aria-label=\"자료실\""));
            assertThat(switchOf(tab, "출석체크")).isEqualTo("false");
            submitForm(client, ME, ME + "/attendance/on", Map.of());
            submitForm(client, ME, ME + "/attendance/on", Map.of());
            submitForm(client, ME, ME + "/link-" + Integer.toHexString("https://example.com/files".hashCode()) + "/on", Map.of());
            submitForm(client, ME, change("mb_two", "on"), Map.of());
            star(client, "mb_three", true);
            tab = page(client, ME);
            assertThat(switchOf(tab, "출석체크")).isEqualTo("true");
            assertThat(mine(tab)).satisfies(inOrder("href=\"/attendance\"", "href=\"https://example.com/files\"", "별 둘", "별 셋"));
            assertThat(tab).as("the icon stays").contains("id=\"attendance-link\"");
            assertThat(page(client, "/boards/mb_two")).as("the same as the star").contains("내 게시판에서 빼기");
            assertThat(phone(client, "/")).contains("href=\"/attendance\"");

            submitForm(client, ME, "/my/boards-shape", Map.of("shape", "ROW"));
            assertThat(part(page(client, "/attendance"), "id=\"my-boards-row\"", "</nav>")).contains("<svg")
                    .containsPattern("href=\"/attendance\" aria-current=\"page\"");
            assertThat(submitForm(client, ME, ME + "/nothing/on", Map.of()).statusCode()).isEqualTo(404);
            siteSettings().put(AttendanceSettings.ENABLED_KEY, "false");
            assertThat(page(client, ME)).as("turned off by the administrator").doesNotContain("출석체크");
            siteSettings().put(AttendanceSettings.ENABLED_KEY, "true");
            submitForm(client, ME, ME + "/attendance/off", Map.of());
            assertThat(part(page(client, "/"), "id=\"my-boards-row\"", "</nav>")).contains("별 둘").doesNotContain("출석체크");
        } finally {
            siteSettings().put(SiteMenu.KEY, "");
            siteSettings().put(AttendanceSettings.ENABLED_KEY, "true");
        }
    }

    /** Apps before the switches know only boards; what else was picked stays when they change something. */
    @Test
    void theAppHasTheWholeMenu() throws Exception {
        assertThat(appCall("GET", MENU, null, null).statusCode()).isEqualTo(401);
        var token = appToken("mb-all", PASSWORD);
        var one = jdbcTemplate.queryForObject("SELECT id FROM boards WHERE code = 'mb_one'", String.class);
        appCall("PUT", MENU + "/attendance", token, null);
        var menu = appCall("PUT", MENU + "/" + one, token, null).body();
        assertThat(JsonPath.<List<String>>read(menu, "$.picked[*].key")).containsExactly("attendance", one);
        assertThat(JsonPath.<List<String>>read(menu, "$.picked[*].board")).containsExactly(null, "mb_one");
        assertThat(JsonPath.<List<String>>read(menu, "$.groups[*].items[*].name")).contains("출석체크", "별 하나", "별 셋");
        assertThat(JsonPath.<Integer>read(menu, "$.most")).isEqualTo(20);
        assertThat(codes(appCall("GET", APP, token, null))).as("only its boards").containsExactly("mb_one");
        assertThat(codes(appCall("PUT", APP + "/mb_two", token, null))).containsExactly("mb_one", "mb_two");
        menu = appCall("PUT", MENU, token, "[\"" + one + "\"]").body();
        assertThat(JsonPath.<List<String>>read(menu, "$.picked[*].name")).containsExactly("별 하나", "출석체크", "별 둘");
        menu = appCall("DELETE", MENU + "/attendance", token, null).body();
        assertThat(JsonPath.<List<String>>read(menu, "$.picked[*].name")).containsExactly("별 하나", "별 둘");
        assertThat(appCall("PUT", MENU + "/nothing", token, null).statusCode()).isEqualTo(404);
    }

    /** They come with the member's own row, which every page reads. */
    @Test
    void showingThemAsksNothingMore() throws Exception {
        var client = member("mb-count");
        page(client, "/boards/mb_one");
        var before = SqlLog.during(() -> page(client, "/boards/mb_one"));
        star(client, "mb_one", true);
        star(client, "mb_two", true);
        page(client, "/boards/mb_one");
        assertThat(SqlLog.during(() -> assertThat(mine(page(client, "/boards/mb_one"))).contains("별 둘"))).hasSameSizeAs(before);
    }

    @Test
    void theAppHasTheSameBoards() throws Exception {
        assertThat(appCall("GET", APP, null, null).statusCode()).isEqualTo(401);
        var token = appToken("mb-app", PASSWORD);
        appCall("PUT", APP + "/mb_one", token, null);
        appCall("PUT", APP + "/mb_one", token, null);
        assertThat(codes(appCall("PUT", APP + "/mb_two", token, null))).containsExactly("mb_one", "mb_two");
        assertThat(codes(appCall("PUT", APP, token, "[\"mb_two\",\"mb_three\"]"))).as("only arranges").containsExactly("mb_two", "mb_one");
        assertThat(mine(page(member("mb-app"), "/"))).satisfies(inOrder("별 둘", "별 하나"));
        assertThat(codes(appCall("DELETE", APP + "/mb_two", token, null))).containsExactly("mb_one");
        assertThat(codes(appCall("GET", APP, token, null))).containsExactly("mb_one");
    }

    private static List<String> codes(HttpResponse<String> answer) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return JsonPath.read(answer.body(), "$[*].code");
    }

    /** A board one may not list cannot be picked, on the site and in the app: its name would show in the menu. */
    @Test
    void aBoardOneMayNotListIsRefused() throws Exception {
        var shut = board(groupRepository.save(new BoardGroup("mb_shut", "닫힌 별 그룹", 0, true)), "mb_shut", "닫힌 별", true);
        var client = member("mb-shut");
        assertThat(submitForm(client, "/boards/mb_one", "/boards/" + shut.getCode() + "/my-board", Map.of("mine", "true")).statusCode())
                .isEqualTo(403);
        assertThat(appCall("PUT", APP + "/mb_shut", appToken("mb-shut", PASSWORD), null).statusCode()).isEqualTo(403);
        submitForm(client, ME, ME + "/" + shut.getId() + "/on", Map.of());
        assertThat(jdbcTemplate.queryForObject("SELECT my_boards FROM user_profiles WHERE nickname = '닫힌별회원'", String.class)).isNull();
    }
}
