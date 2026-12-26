package com.javaboard.controller.app;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Recommend, scrap, polls and editor images in the app, on a board that uses them all, with the web's rules.
 * Usernames start with "appact-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppBoardActionsTest extends BoardWebTest {

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("appact-writer", "앱기능쓴이", "appact-reader", "앱기능읽은이", "appact-manager", "앱기능관리자"));
        var group = openGroup("appact_group", "앱 기능 그룹");
        board = boardRepository.save(new Board(group, "appact_board", new BoardSettings("appact_board", null, 10,
                DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(true, true, true), true, true,
                BoardAttachments.OFF, new BoardEditor(ContentFormat.RICH, 1024), NewMark.DEFAULT,
                BoardSettings.DEFAULT_SKIN, BoardSettings.DEFAULT_SKIN, true)));
    }

    /** The app has no notice field and older ones may leave out others: what an edit does not say stays. */
    @Test
    void anEditThatDoesNotSayNoticeOrSecretLeavesThem() throws Exception {
        var optional = board(openGroup("appact_group2", "앱 수정 그룹"), "appact_edit", "앱 수정", true);
        grantDefaults("BOARD", optional.getId());
        allow("BOARD", optional.getId(), AclPermission.MANAGE, AclSubjectType.USER, userId("appact-manager"));
        jdbcTemplate.update("UPDATE boards SET secret_mode = 'OPTIONAL' WHERE id = ?", optional.getId());
        var articles = "/api/v1/boards/appact_edit/articles";
        var manager = appToken("appact-manager", PASSWORD);
        var created = appCall("POST", articles, manager,
                "{\"title\":\"공지 글\",\"content\":\"내용\",\"notice\":true}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        long id = ((Number) JsonPath.read(created.body(), "$.id")).longValue();
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", id);
        var post = articles + "/" + id;

        assertThat(appCall("PUT", post, manager, "{\"title\":\"고친 공지\",\"content\":\"내용\"}").statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForMap("SELECT title, is_notice, is_secret FROM articles WHERE id = ?", id))
                .containsEntry("TITLE", "고친 공지").containsEntry("IS_NOTICE", true).containsEntry("IS_SECRET", true);

        assertThat(appCall("PUT", post, manager,
                "{\"title\":\"고친 공지\",\"content\":\"내용\",\"notice\":false,\"secret\":false}").statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForMap("SELECT is_notice, is_secret FROM articles WHERE id = ?", id))
                .containsEntry("IS_NOTICE", false).containsEntry("IS_SECRET", false);
    }

    /** A poll time in the service time zone, as the app sends it. */
    private static String inDays(int days) {
        return LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(days)), ZoneId.of("Asia/Seoul"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
    }

    private String articles() {
        return "/api/v1/boards/" + board.getCode() + "/articles";
    }

    private long post(String token, String json) throws Exception {
        var created = appCall("POST", articles(), token, json);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return ((Number) JsonPath.read(created.body(), "$.id")).longValue();
    }

    @Test
    void membersRecommendAndScrapAPost() throws Exception {
        var writer = appToken("appact-writer", PASSWORD);
        var reader = appToken("appact-reader", PASSWORD);
        long id = post(writer, "{\"title\":\"추천 글\",\"content\":\"내용\"}");
        var post = articles() + "/" + id;

        var view = appCall("GET", post, reader, null);
        assertThat((Boolean) JsonPath.read(view.body(), "$.votes.canVote")).isTrue();
        assertThat((Boolean) JsonPath.read(view.body(), "$.scrapped")).isFalse();
        assertThat((Object) JsonPath.read(view.body(), "$.poll")).isNull();

        var vote = appCall("POST", post + "/vote", reader, "{\"type\":\"UP\"}");
        assertThat(vote.statusCode()).as(vote.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(vote.body(), "$.message")).isEqualTo("추천했습니다.");
        assertThat((Integer) JsonPath.read(vote.body(), "$.state.recommends")).isEqualTo(1);
        assertThat((String) JsonPath.read(vote.body(), "$.state.mine")).isEqualTo("UP");
        assertThat(appCall("POST", post + "/vote", writer, "{\"type\":\"UP\"}").statusCode()).isEqualTo(403);
        assertThat(appCall("POST", post + "/vote", null, "{\"type\":\"UP\"}").statusCode()).isEqualTo(401);

        assertThat(appCall("PUT", post + "/scrap", reader, null).body()).isEqualTo("{\"scrapped\":true}");
        assertThat((Boolean) JsonPath.read(appCall("GET", post, reader, null).body(), "$.scrapped")).isTrue();
        var scraps = appCall("GET", "/api/v1/me/scraps", reader, null);
        assertThat((String) JsonPath.read(scraps.body(), "$.rows[0].title")).isEqualTo("추천 글");
        long scrapId = ((Number) JsonPath.read(scraps.body(), "$.rows[0].scrapId")).longValue();
        assertThat(appCall("DELETE", "/api/v1/me/scraps/" + scrapId, reader, null).statusCode()).isEqualTo(204);
        assertThat(appCall("PUT", post + "/scrap", reader, null).statusCode()).isEqualTo(200);
        assertThat(appCall("DELETE", post + "/scrap", reader, null).body()).isEqualTo("{\"scrapped\":false}");
    }

    /** Sent again after a lost answer, PUT and DELETE leave the vote as asked; POST presses the button again. */
    @Test
    void aVoteSetTwiceStays() throws Exception {
        var reader = appToken("appact-reader", PASSWORD);
        long id = post(appToken("appact-writer", PASSWORD), "{\"title\":\"다시 보낸 추천\",\"content\":\"내용\"}");
        var vote = articles() + "/" + id + "/vote";

        assertVotes(appCall("PUT", vote, reader, "{\"type\":\"UP\"}"), "추천했습니다.", 1, 0, "UP");
        assertVotes(appCall("PUT", vote, reader, "{\"type\":\"UP\"}"), "이미 추천했습니다.", 1, 0, "UP");
        assertVotes(appCall("PUT", vote, reader, "{\"type\":\"DOWN\"}"), "추천을 비추천으로 바꿨습니다.", 0, 1, "DOWN");
        assertVotes(appCall("DELETE", vote, reader, null), "비추천을 취소했습니다.", 0, 0, null);
        assertVotes(appCall("DELETE", vote, reader, null), "누른 추천이 없습니다.", 0, 0, null);
        assertVotes(appCall("POST", vote, reader, "{\"type\":\"UP\"}"), "추천했습니다.", 1, 0, "UP");
        assertVotes(appCall("POST", vote, reader, "{\"type\":\"UP\"}"), "추천을 취소했습니다.", 0, 0, null);

        assertThat(appCall("PUT", vote, appToken("appact-writer", PASSWORD), "{\"type\":\"UP\"}").statusCode())
                .as("one's own post").isEqualTo(403);
        assertThat(appCall("PUT", vote, null, "{\"type\":\"UP\"}").statusCode()).isEqualTo(401);
        assertThat(appCall("DELETE", vote, null, null).statusCode()).isEqualTo(401);
        assertThat(appCall("PUT", vote, reader, "{}").statusCode()).isEqualTo(400);
    }

    private static void assertVotes(HttpResponse<String> answer, String message, int up, int down, String mine) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        var json = JsonPath.parse(answer.body());
        assertThat(json.<String>read("$.message")).isEqualTo(message);
        assertThat(json.<Integer>read("$.state.recommends")).as(message).isEqualTo(up);
        assertThat(json.<Integer>read("$.state.disrecommends")).as(message).isEqualTo(down);
        assertThat(json.<String>read("$.state.mine")).as(message).isEqualTo(mine);
    }

    @Test
    void theAuthorMakesAPollAndMembersVoteOnce() throws Exception {
        var writer = appToken("appact-writer", PASSWORD);
        var reader = appToken("appact-reader", PASSWORD);
        long id = post(writer, "{\"title\":\"투표 글\",\"content\":\"골라 주세요\"}");
        var poll = articles() + "/" + id + "/poll";

        var notMine = appCall("POST", poll, reader, "{\"title\":\"남의 투표\",\"options\":[\"a\",\"b\"],"
                + "\"endsAt\":\"" + inDays(30) + "\",\"resultVisibility\":\"ALWAYS\"}");
        assertThat(notMine.statusCode()).as(notMine.body()).isEqualTo(403);
        var created = appCall("POST", poll, writer, "{\"title\":\"점심 메뉴\",\"options\":[\"국수\",\"비빔밥\"],"
                + "\"endsAt\":\"" + inDays(30) + "\",\"resultVisibility\":\"ALWAYS\"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(created.body(), "$.state.title")).isEqualTo("점심 메뉴");
        assertThat((Boolean) JsonPath.read(created.body(), "$.state.canEdit")).isTrue();

        var seen = appCall("GET", poll, reader, null);
        assertThat((Boolean) JsonPath.read(seen.body(), "$.canVote")).isTrue();
        long option = ((Number) JsonPath.read(seen.body(), "$.options[1].id")).longValue();
        var voted = appCall("POST", poll + "/vote", reader, "{\"options\":[" + option + "]}");
        assertThat(voted.statusCode()).as(voted.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(voted.body(), "$.state.voted")).isTrue();
        assertThat((Boolean) JsonPath.read(voted.body(), "$.state.options[1].mine")).isTrue();
        assertThat(appCall("POST", poll + "/vote", reader, "{\"options\":[" + option + "]}").statusCode()).isEqualTo(409);

        // Members voted: only the end changes.
        var form = appCall("GET", poll + "/form", writer, null);
        assertThat((Boolean) JsonPath.read(form.body(), "$.locked")).isTrue();
        assertThat(appCall("GET", poll + "/form", null, null).statusCode()).isEqualTo(401);
        var edited = appCall("PUT", poll, writer, "{\"title\":\"바뀐 제목\",\"options\":[\"x\",\"y\"],\"endsAt\":\"" + inDays(60) + "\","
                + "\"resultVisibility\":\"ALWAYS\"}");
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(edited.body(), "$.state.title")).isEqualTo("점심 메뉴");
        var older = appCall("PUT", poll, writer, "{\"title\":\"점심 메뉴\",\"options\":[\"국수\",\"비빔밥\"],\"endsAt\":\"" + inDays(30)
                + "\",\"resultVisibility\":\"ALWAYS\",\"shown\":\"" + JsonPath.read(form.body(), "$.form.shown") + "\"}");
        assertThat(older.statusCode()).as("from the screen opened before the end was changed").isEqualTo(409);
        assertThat((String) JsonPath.read(appCall("GET", articles() + "/" + id, reader, null).body(), "$.poll.title"))
                .isEqualTo("점심 메뉴");

        assertThat((String) JsonPath.read(appCall("POST", poll + "/close", writer, null).body(), "$.state.state"))
                .isEqualTo("CLOSED");
    }

    @Test
    void aReplyIsWrittenUnderAPostAndAPollNobodyVotedOnIsDeleted() throws Exception {
        var writer = appToken("appact-writer", PASSWORD);
        var reader = appToken("appact-reader", PASSWORD);
        long id = post(writer, "{\"title\":\"답글 받을 글\",\"content\":\"내용\"}");

        var replied = appCall("POST", articles() + "/" + id + "/replies", reader, "{\"title\":\"앱 답글\",\"content\":\"답\"}");
        assertThat(replied.statusCode()).as(replied.body()).isEqualTo(201);
        long reply = ((Number) JsonPath.read(replied.body(), "$.id")).longValue();
        assertThat(jdbcTemplate.queryForMap("SELECT thread_no, reply_path FROM articles WHERE id = ?", reply))
                .as("in the thread of the post, below it")
                .containsEntry("THREAD_NO", jdbcTemplate.queryForObject("SELECT thread_no FROM articles WHERE id = ?", Long.class, id))
                .satisfies(row -> assertThat(String.valueOf(row.get("REPLY_PATH"))).isNotEmpty());
        assertThat(appCall("POST", articles() + "/" + id + "/replies", null, "{\"title\":\"x\",\"content\":\"y\"}").statusCode())
                .isEqualTo(401);
        assertThat(appCall("POST", articles() + "/" + id + "/replies", reader, "{\"title\":\"\",\"content\":\"답\"}").statusCode())
                .as("a title is needed").isEqualTo(400);

        var poll = articles() + "/" + id + "/poll";
        assertThat(appCall("GET", poll, reader, null).statusCode()).as("none yet").isEqualTo(404);
        var form = "{\"title\":\"지울 투표\",\"options\":[\"a\",\"b\"],\"endsAt\":\"" + inDays(3) + "\",\"resultVisibility\":\"ALWAYS\"}";
        assertThat(appCall("POST", poll, writer, form).statusCode()).isEqualTo(201);
        assertThat(appCall("POST", poll, writer, form).statusCode()).as("one per post").isEqualTo(409);
        assertThat(appCall("DELETE", poll, reader, null).statusCode()).as("not the author").isEqualTo(403);
        assertThat(appCall("DELETE", poll, writer, null).statusCode()).isEqualTo(204);
        assertThat(appCall("GET", poll, reader, null).statusCode()).isEqualTo(404);
    }

    @Test
    void anEditorPostCarriesAPictureUploadedFromTheApp() throws Exception {
        var writer = appToken("appact-writer", PASSWORD);
        var uploaded = appMultipart("POST", "/api/v1/boards/" + board.getCode() + "/images", writer,
                List.of(new Part("file", "그림.png", "image/png", png(30, 20))));
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(200);
        long image = ((Number) JsonPath.read(uploaded.body(), "$.id")).longValue();
        assertThat((String) JsonPath.read(uploaded.body(), "$.url"))
                .isEqualTo("/api/v1/boards/" + board.getCode() + "/images/" + image);

        var doc = "{\\\"type\\\":\\\"doc\\\",\\\"content\\\":[{\\\"type\\\":\\\"image\\\",\\\"attrs\\\":{\\\"id\\\":" + image + "}}]}";
        long id = post(writer, "{\"title\":\"그림 글\",\"content\":\"그림\",\"contentDoc\":\"" + doc + "\"}");
        var view = appCall("GET", articles() + "/" + id, writer, null);
        // The picture's address is the app's (takes the token), not the web page's.
        assertThat((String) JsonPath.read(view.body(), "$.article.contentHtml"))
                .contains("src=\"/api/v1/boards/" + board.getCode() + "/images/" + image)
                .doesNotContain("\"/boards/" + board.getCode() + "/images/");

        try (var client = java.net.http.HttpClient.newHttpClient()) {
            var picture = client.send(request("/api/v1/boards/" + board.getCode() + "/images/" + image)
                    .header("Authorization", "Bearer " + writer).GET().build(),
                    java.net.http.HttpResponse.BodyHandlers.ofByteArray());
            assertThat(picture.statusCode()).isEqualTo(200);
        }
    }
}
