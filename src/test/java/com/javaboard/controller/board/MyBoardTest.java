package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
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

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 내 게시판 (MyBoards): the star of a board, the shapes of the menu on a wide screen, the row of names on a phone, the row of
 * 내 정보 and the app's addresses, which share one list. Usernames start with "mb-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MyBoardTest extends BoardWebTest {

    private static final String ME = "/my/profile?edit=my-boards";
    private static final String APP = "/api/v1/me/boards";

    private final List<Board> many = new ArrayList<>();
    private BoardGroup group;

    @BeforeAll
    void seed() {
        members(Map.of("mb-star", "별누른회원", "mb-menu", "메뉴모양회원", "mb-full", "열개회원", "mb-order", "순서회원",
                "mb-app", "앱별회원", "mb-count", "조회수별회원", "mb-shut", "닫힌별회원"));
        group = openGroup("mb_group", "별 그룹");
        board(group, "mb_one", "별 하나", true);
        board(group, "mb_two", "별 둘", true);
        board(group, "mb_three", "별 셋", true);
        for (int i = 1; i <= 11; i++) {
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

        assertThat(page(client, ME)).contains("id=\"row-my-boards\"").containsPattern("id=\"my-shape-top\"[^>]* checked=\"checked\"");
        assertThat(page(client, "/")).doesNotContain("id=\"all-boards\"").doesNotContain("id=\"my-boards-row\"");
        submitForm(client, ME, "/my/boards-shape", Map.of("shape", "FOLD"));
        assertThat(page(client, "/")).contains("id=\"my-boards\"").contains("id=\"all-boards\"").doesNotContain("id=\"my-boards-row\"");
        submitForm(client, ME, "/my/boards-shape", Map.of("shape", "ROW"));
        assertThat(page(client, "/")).doesNotContain("id=\"my-boards\"").doesNotContain("id=\"all-boards\"")
                .satisfies(page -> assertThat(part(page, "id=\"my-boards-row\"", "</nav>")).contains("별 셋"));
        assertThat(submitForm(client, ME, "/my/boards-shape", Map.of("shape", "NONE")).statusCode()).isEqualTo(400);
    }

    @Test
    void theEleventhIsRefusedAndABoardNotSeenAnyMoreGivesWay() throws Exception {
        var client = member("mb-full");
        for (var board : many.subList(0, 10)) {
            star(client, board.getCode(), true);
        }
        var last = many.get(10);
        assertThat(location(star(client, last.getCode(), true))).startsWith("/boards/" + last.getCode());
        assertThat(page(client, "/boards/" + last.getCode())).contains("내 게시판은 10개까지 넣을 수 있습니다.").contains("내 게시판에 넣기");
        assertThat(mine(page(client, "/"))).doesNotContain(last.getName() + "<");

        var closed = many.get(9);
        jdbcTemplate.update("UPDATE boards SET is_active = FALSE WHERE id = ?", closed.getId());
        assertThat(mine(page(client, "/"))).contains("별 여럿9").doesNotContain("별 여럿10");
        star(client, last.getCode(), true);
        assertThat(mine(page(client, "/"))).contains("별 여럿11");
    }

    @Test
    void theOrderChangesOnMyPage() throws Exception {
        var client = member("mb-order");
        assertThat(page(client, "/my/profile")).as("nothing to arrange yet").doesNotContain("row-my-boards");
        for (var code : List.of("mb_one", "mb_two", "mb_three")) {
            star(client, code, true);
        }
        assertThat(location(submitForm(client, ME, "/my/boards/mb_three/up", Map.of()))).isEqualTo(ME + "#row-my-boards");
        assertThat(mine(page(client, "/"))).satisfies(inOrder("별 하나", "별 셋", "별 둘"));
        submitForm(client, ME, "/my/boards/mb_one/down", Map.of());
        submitForm(client, ME, "/my/boards/mb_three/up", Map.of());
        assertThat(mine(page(client, "/"))).as("the first goes no higher").satisfies(inOrder("별 셋", "별 하나", "별 둘"));
        submitForm(client, ME, "/my/boards/mb_one/drop", Map.of());
        assertThat(mine(page(client, "/"))).satisfies(inOrder("별 셋", "별 둘")).doesNotContain("별 하나");
        assertThat(submitForm(client, ME, "/my/boards/mb_one/away", Map.of()).statusCode()).isEqualTo(404);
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
        assertThat(jdbcTemplate.queryForObject("SELECT my_boards FROM user_profiles WHERE nickname = '닫힌별회원'", String.class)).isNull();
    }
}
