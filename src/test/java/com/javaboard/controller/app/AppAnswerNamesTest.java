package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The names apps count on in the JSON answers: a refusal's {@code code} and {@code errors}, a list's {@code page} and
 * {@code totalPages}, and times as ISO 8601. An app in a store cannot be changed with the server, so a name that goes
 * missing here breaks it. Usernames start with "appname-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppAnswerNamesTest extends BoardWebTest {

    private static final String DAY_AND_TIME = "\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}";

    private Board board;
    private String writer;
    private String reader;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("appname-writer", "이름쓴이", "appname-reader", "이름읽은이"));
        board = board(openGroup("appname_group", "앱 이름 그룹"), "appname_board", "앱 이름", true);
        writer = appToken("appname-writer", PASSWORD);
        reader = appToken("appname-reader", PASSWORD);
    }

    private String articles() {
        return "/api/v1/boards/" + board.getCode() + "/articles";
    }

    private static void assertCode(HttpResponse<String> answer, int status, String code) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(status);
        assertThat(JsonPath.<String>read(answer.body(), "$.code")).as(answer.body()).isEqualTo(code);
        assertThat(JsonPath.<String>read(answer.body(), "$.detail")).isNotBlank();
    }

    @Test
    void everyRefusalHasACode() throws Exception {
        assertCode(appCall("GET", "/api/v1/boards/appname_none", null, null), 404, "NOT_FOUND");
        assertCode(appCall("GET", "/api/v1/nothing-here", reader, null), 404, "NOT_FOUND");
        assertCode(appCall("POST", articles(), null, "{\"title\":\"a\",\"content\":\"b\"}"), 401, "UNAUTHORIZED");
        assertCode(appCall("GET", "/api/v1/me", "wrong-token", null), 401, "UNAUTHORIZED");
        assertCode(appSignIn("appname-reader", "Wrong!pass9"), 401, "UNAUTHORIZED");
        assertCode(appCall("PATCH", articles(), reader, "{}"), 405, "METHOD_NOT_ALLOWED");
        assertCode(appCall("POST", articles(), reader, "{"), 400, "BAD_REQUEST");
    }

    @Test
    void aRefusedFormSaysWhyFieldByField() throws Exception {
        var post = appCall("POST", articles(), writer, "{\"title\":\"\",\"content\":\"\"}");
        assertCode(post, 400, "INVALID_FIELDS");
        assertThat(JsonPath.<Map<String, List<String>>>read(post.body(), "$.errors")).containsKeys("title", "content");
        assertThat(JsonPath.<Map<String, List<String>>>read(post.body(), "$.errors").values().stream().flatMap(List::stream))
                .contains(JsonPath.<String>read(post.body(), "$.detail"));

        var comment = appCall("POST", articles() + "/" + write("칸별 이유") + "/comments", reader, "{\"content\":\"\"}");
        assertCode(comment, 400, "INVALID_FIELDS");
        assertThat(JsonPath.<Map<String, List<String>>>read(comment.body(), "$.errors")).containsKey("content");

        var page = appCall("GET", articles() + "?page=abc", null, null);
        assertCode(page, 400, "INVALID_FIELDS");
        assertThat(JsonPath.<String>read(page.body(), "$.detail")).isEqualTo("page 값이 올바르지 않습니다.");
        assertThat(JsonPath.<Map<String, List<String>>>read(page.body(), "$.errors")).containsKey("page");
    }

    private long write(String title) throws Exception {
        var created = appCall("POST", articles(), writer, "{\"title\":\"" + title + "\",\"content\":\"내용\"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return ((Number) JsonPath.read(created.body(), "$.id")).longValue();
    }

    /** The older names ({@code pages}, {@code nav}, {@code writtenAt}, {@code createdAt}) stay for apps already out. */
    @Test
    void listsNameTheirPageAndTimesTheSameWay() throws Exception {
        long id = write("쪽 이름");
        assertThat(appCall("POST", articles() + "/" + id + "/comments", reader, "{\"content\":\"댓글을 답니다\"}").statusCode())
                .isEqualTo(201);

        assertPage(appCall("GET", articles(), null, null));
        var comments = appCall("GET", articles() + "/" + id + "/comments", writer, null);
        assertPage(comments);
        assertThat(JsonPath.<Integer>read(comments.body(), "$.pages.current")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(comments.body(), "$.pages.total")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(comments.body(), "$.count")).isEqualTo(1);
        assertThat(JsonPath.<String>read(comments.body(), "$.items[0].writtenAt")).matches(DAY_AND_TIME);
        assertThat(JsonPath.<String>read(appCall("GET", articles() + "/" + id, writer, null).body(), "$.article.writtenAt"))
                .as("an open post tells its day, also today").matches(DAY_AND_TIME);
        assertRecent(JsonPath.read(comments.body(), "$.items[0].writtenTime"));
        assertRecent(JsonPath.read(appCall("GET", articles() + "/" + id, writer, null).body(),
                "$.comments.items[0].writtenTime"));

        var notifications = appCall("GET", "/api/v1/notifications", writer, null);
        assertPage(notifications);
        assertThat(JsonPath.<Integer>read(notifications.body(), "$.nav.current")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(notifications.body(), "$.nav.total")).isEqualTo(1);
        assertThat(JsonPath.<String>read(notifications.body(), "$.items[0].createdAt")).isNotBlank();
        assertRecent(JsonPath.read(notifications.body(), "$.items[0].createdTime"));
    }

    private static void assertPage(HttpResponse<String> answer) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(answer.body(), "$.page")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(answer.body(), "$.totalPages")).isEqualTo(1);
    }

    private static void assertRecent(String time) {
        assertThat(Instant.parse(time)).isBetween(Instant.now().minusSeconds(300), Instant.now().plusSeconds(5));
    }
}
