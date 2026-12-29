package com.javaboard.controller.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.service.restriction.SiteRestrictions;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An AI app writing for a member: only while administrators have it on, the member ticked it when connecting the app and
 * the board takes it, by the web's rules; otherwise the app does not even see the tools. What it writes is published
 * once, keeps the app, and the member is told. Usernames start with "mcpx-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpWritingSecurityTest extends McpTestSupport {

    private Board writable;
    private Board readOnly;
    private long post;
    private String writer;
    private String reader;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("mcpx-writer", "엠씨쓰는이", "mcpx-reader", "엠씨읽는이", "mcpx-off", "엠씨꺼진때", "mcpx-many", "엠씨많이"));
        var group = openGroup("mcpx_group", "엠씨피 쓰기 그룹");
        writable = board(group, "mcpx_free", "엠씨피 쓰기", true);
        readOnly = board(group, "mcpx_read", "엠씨피 읽기만", true);
        writable(true);
        post = write(member("mcpx-reader"), writable, "댓글 받을 글", "읽는이가 쓴 본문");
        on();
        writer = JsonPath.read(connect("mcpx-writer", "쓰는 앱", true).body(), "$.access_token");
        reader = accessToken("mcpx-reader", "읽는 앱");
    }

    @BeforeEach
    void on() {
        open();
        setting("mcp.member_write_enabled", "true");
        setting("mcp.member_write_app_hosts", "ai.example.com");
    }

    private void writable(boolean on) {
        transactionTemplate.executeWithoutResult(status -> entityManager.find(Board.class, writable.getId()).changeMcpWritable(on));
        directory.forget();
    }

    private List<String> tools(String path, String token) throws Exception {
        return JsonPath.read(modern(path, token, "tools/list", null, null).body(), "$.result.tools[*].name");
    }

    private static String post(String board, String title, String more) {
        return "{\"board\":\"" + board + "\",\"title\":\"" + title + "\",\"text\":\"첫 줄\\n둘째 줄\"" + more + "}";
    }

    private int posts(String title) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM articles WHERE title = ?", Integer.class, title);
    }

    private void refused(String token, String arguments) throws Exception {
        var answer = modern(MEMBER, token, "tools/call", "write_post", arguments);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(400);
        assertThat(answer.body()).contains("Unknown tool");
    }

    @Test
    void aPostAndACommentArePublishedAtOnceWithTheAppAndTheMemberIsTold() throws Exception {
        assertThat(tools(MEMBER, writer)).contains("write_post", "write_comment");
        assertThat(tool(MEMBER, writer, "list_boards", "{}")).contains("\"can_post\":true", "\"can_comment\":true");
        long id = ((Number) JsonPath.read(tool(MEMBER, writer, "write_post", post("mcpx_free", "앱이 올린 글", "")), "$.id")).longValue();
        assertThat(send(request("/boards/mcpx_free/" + id).GET()).body()).contains("앱이 올린 글", "둘째 줄", "엠씨쓰는이")
                .doesNotContain("쓰는 앱");
        long comment = ((Number) JsonPath.read(tool(MEMBER, writer, "write_comment",
                "{\"board\":\"mcpx_free\",\"id\":" + post + ",\"text\":\"앱이 단 댓글\"}"), "$.comment")).longValue();
        assertThat(tool(MEMBER, writer, "read_post", "{\"board\":\"mcpx_free\",\"id\":" + post + "}")).contains("\"id\":" + comment);
        tool(MEMBER, writer, "write_comment", "{\"board\":\"mcpx_free\",\"id\":" + post + ",\"text\":\"앱이 단 답글\",\"reply_to\":" + comment + "}");

        var app = jdbcTemplate.queryForObject("SELECT mcp_client_id FROM articles WHERE id = ?", Long.class, id);
        assertThat(jdbcTemplate.queryForObject("SELECT client_name FROM mcp_clients WHERE id = ?", String.class, app)).isEqualTo("쓰는 앱");
        assertThat(jdbcTemplate.queryForObject("SELECT mcp_client_id FROM article_comments WHERE id = ?", Long.class, comment)).isEqualTo(app);
        assertThat(page(member("mcpx-writer"), "/notifications")).contains("이 내 이름으로 글이나 댓글을 올렸습니다", "앱이 올린 글");
    }

    @Test
    void whileWritingIsOffNothingAboutItIsSeen() throws Exception {
        setting("mcp.member_write_enabled", "false");
        assertThat(tools(MEMBER, writer)).contains("read_post").doesNotContain("write_post", "write_comment");
        refused(writer, post("mcpx_free", "꺼진 때의 글", ""));
        assertThat(tool(MEMBER, writer, "list_boards", "{}")).doesNotContain("can_post");
        assertThat(legacy(MEMBER, writer, "initialize", "{}").body()).contains("read-only").doesNotContain("write_post");
        assertThat(send(request("/.well-known/oauth-authorization-server").GET()).body()).doesNotContain("\"write\"");
        var clientId = register("꺼진 때의 앱");
        assertThat(page(member("mcpx-off"), authorizePath(clientId, challenge(verifier()), "s"))).contains("id=\"mcp-allow\"")
                .doesNotContain("id=\"mcp-write\"");
        // Ticked by hand while off: the connection is for reading, also once writing is switched on.
        var answer = connect("mcpx-off", "몰래 쓰려는 앱", true);
        assertThat((String) JsonPath.read(answer.body(), "$.scope")).isEqualTo("read");
        setting("mcp.member_write_enabled", "true");
        refused(JsonPath.read(answer.body(), "$.access_token"), post("mcpx_free", "꺼진 때의 글", ""));
        assertThat(posts("꺼진 때의 글")).isZero();
    }

    @Test
    void whileTheSiteIsRestrictedAppsWriteNothingAndWithoutSigningInReadNothingOfTheMember() throws Exception {
        try {
            setting(SiteRestrictions.READ_ONLY_KEY, "true");
            assertThat(tools(MEMBER, writer)).contains("read_post").doesNotContain("write_post", "write_comment");
            refused(writer, post("mcpx_free", "읽기 전용 때의 앱 글", ""));
            setting(SiteRestrictions.SIGN_IN_CLOSED_KEY, "true");
            var answer = modern(MEMBER, writer, "tools/list", null, null);
            assertThat(answer.statusCode()).as(answer.body()).isEqualTo(403);
            assertThat(answer.body()).contains("SIGN_IN_CLOSED");
            assertThat(tools(GUEST, null)).contains("read_post");
        } finally {
            setting(SiteRestrictions.READ_ONLY_KEY, "false");
            setting(SiteRestrictions.SIGN_IN_CLOSED_KEY, "false");
        }
        assertThat(tools(MEMBER, writer)).contains("write_post");
        assertThat(posts("읽기 전용 때의 앱 글")).isZero();
    }

    @Test
    void onlyAnAppTheMemberLetsWriteMay() throws Exception {
        assertThat(tools(MEMBER, reader)).doesNotContain("write_post");
        refused(reader, post("mcpx_free", "허락 없는 글", ""));
        assertThat(tools(GUEST, null)).doesNotContain("write_post", "write_comment");
        assertThat(posts("허락 없는 글")).isZero();
        assertThat(page(member("mcpx-off"), authorizePath(register("묻는 앱"), challenge(verifier()), "s")))
                .contains("id=\"mcp-write\"", "id=\"mcp-write-warning\"").doesNotContain("id=\"mcp-write\" checked");
        assertThat(page(member("mcpx-writer"), "/my/profile")).contains("사용, 읽기와 쓰기<");
        assertThat(page(member("mcpx-reader"), "/my/profile")).contains("사용, 읽기만<");
    }

    @Test
    void onlyAppsOfTheListedSitesMayBeLetWriteAndOneTakenOffStopsAtOnce() throws Exception {
        setting("mcp.member_write_app_hosts", "claude.ai");
        refused(writer, post("mcpx_free", "목록에 없는 앱의 글", ""));
        assertThat(tools(MEMBER, writer)).contains("read_post").doesNotContain("write_post");
        // A well-known address beside its own does not make the app one of that site.
        var disguised = register("Claude", REDIRECT, "https://claude.ai/api/mcp/auth_callback");
        assertThat(page(member("mcpx-off"), authorizePath(disguised, challenge(verifier()), "s"))).contains("id=\"mcp-allow\"")
                .doesNotContain("id=\"mcp-write\"");
        assertThat((String) JsonPath.read(connect("mcpx-off", "목록에 없는 앱", true).body(), "$.scope")).isEqualTo("read");
        setting("mcp.member_write_app_hosts", "");
        assertThat(tools(MEMBER, writer)).contains("write_post");
        assertThat(posts("목록에 없는 앱의 글")).isZero();
    }

    @Test
    void aBoardNotOpenedForWritingRefuses() throws Exception {
        assertThat(toolError(MEMBER, writer, "write_post", post("mcpx_read", "안 연 게시판 글", ""))).contains("받지 않습니다");
        writable(false);
        try {
            assertThat(toolError(MEMBER, writer, "write_comment", "{\"board\":\"mcpx_free\",\"id\":" + post + ",\"text\":\"닫힌 댓글\"}"))
                    .contains("받지 않습니다");
        } finally {
            writable(true);
        }
        assertThat(posts("안 연 게시판 글")).isZero();
    }

    @Test
    void theWebsRulesAndTheRequestIdHold() throws Exception {
        assertThat(toolError(MEMBER, writer, "write_post", post("mcpx_free", "가".repeat(201), ""))).contains("200자");
        var once = ",\"request_id\":\"" + UUID.randomUUID() + "\"";
        var first = tool(MEMBER, writer, "write_post", post("mcpx_free", "한 번만 올린 글", once));
        assertThat(tool(MEMBER, writer, "write_post", post("mcpx_free", "한 번만 올린 글", once))).isEqualTo(first);
        assertThat(posts("한 번만 올린 글")).isEqualTo(1);
    }

    /** A question's reward is the member's points: refused, while the question without one is published. */
    @Test
    void aRewardIsNotPutUpForTheMember() throws Exception {
        jdbcTemplate.update("UPDATE boards SET skin = 'qna' WHERE id = ?", writable.getId());
        directory.forget();
        setting("point.enabled", "true");
        jdbcTemplate.update("UPDATE users SET points = 1000 WHERE username = 'mcpx-writer'");
        try {
            assertThat(toolError(MEMBER, writer, "write_post", post("mcpx_free", "앱이 포인트를 건 질문", ",\"fields\":{\"reward\":\"500\"}")))
                    .contains("포인트를 걸 수는 없습니다", "reward 없이");
            assertThat(posts("앱이 포인트를 건 질문")).isZero();
            tool(MEMBER, writer, "write_post", post("mcpx_free", "앱이 올린 포인트 없는 질문", ",\"fields\":{\"reward\":\"\"}"));
            assertThat(posts("앱이 올린 포인트 없는 질문")).isEqualTo(1);
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM point_histories h JOIN users u ON u.id = h.user_id "
                    + "WHERE u.username = 'mcpx-writer' AND h.ref_action = 'QNA_HOLD'", Integer.class)).isZero();
        } finally {
            setting("point.enabled", "false");
            jdbcTemplate.update("UPDATE boards SET skin = 'basic' WHERE id = ?", writable.getId());
            directory.forget();
        }
    }

    @Test
    void theWritingLimitStopsWritingButNotReading() throws Exception {
        String many = JsonPath.read(connect("mcpx-many", "많이 쓰는 앱", true).body(), "$.access_token");
        setting("mcp.member_write_rate_limits", "1시간 1");
        tool(MEMBER, many, "write_post", post("mcpx_free", "한도 안의 글", ""));
        assertThat(toolError(MEMBER, many, "write_post", post("mcpx_free", "한도 밖의 글", ""))).contains("넘었습니다");
        assertThat(posts("한도 밖의 글")).isZero();
        tool(MEMBER, many, "list_boards", "{}");
    }
}
