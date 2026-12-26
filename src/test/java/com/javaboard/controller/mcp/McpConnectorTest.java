package com.javaboard.controller.mcp;

import com.javaboard.domain.board.Board;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The visitors' MCP address: off until administrators open it, both protocol revisions, the read tools within what a
 * visitor may read on the web, boards closed to AI apps, members who keep their writing from AI apps, answer size
 * limits and the request limit. Usernames start with "mcpc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpConnectorTest extends McpTestSupport {

    private Board board;
    private Board closed;
    private long post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("mcpc-writer", "엠씨피글쓴이", "mcpc-hider", "엠씨피숨김"));
        var group = openGroup("mcpc_group", "엠씨피 그룹");
        board = board(group, "mcpc_board", "엠씨피 게시판", true);
        closed = board(group, "mcpc_closed", "엠씨피 닫힌", true);
        var writer = member("mcpc-writer");
        post = write(writer, board, "엠씨피 첫 글", "엠씨피본문 " + "가".repeat(600));
        submitForm(writer, "/boards/mcpc_board/" + post, "/boards/mcpc_board/" + post + "/comments",
                Map.of("content", "엠씨피 댓글"));
        write(writer, closed, "닫힌 게시판 글", "닫힌본문");
        transactionTemplate.executeWithoutResult(status -> entityManager.find(Board.class, closed.getId()).changeMcpOpen(false));
        directory.forget();
    }

    @Test
    void bothAddressesAreClosedUntilAdministratorsOpenThem() throws Exception {
        assertThat(legacy(GUEST, null, "initialize", "{}").statusCode()).isEqualTo(404);
        assertThat(legacy(MEMBER, null, "initialize", "{}").statusCode()).isEqualTo(404);
        setting("mcp.guest_enabled", "true");
        assertThat(legacy(GUEST, null, "initialize", "{}").statusCode()).isEqualTo(200);
        assertThat(legacy(MEMBER, null, "initialize", "{}").statusCode()).as("the member address stays closed").isEqualTo(404);
    }

    @Test
    void theOlderRevisionsStartWithInitialize() throws Exception {
        open();
        var init = legacy(GUEST, null, "initialize", "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{}}");
        assertThat(init.statusCode()).as(init.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(init.body(), "$.result.protocolVersion")).isEqualTo("2025-06-18");
        assertThat((String) JsonPath.read(init.body(), "$.result.serverInfo.name")).isEqualTo("javaboard");
        var notified = post(GUEST, null, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        assertThat(notified.statusCode()).isEqualTo(202);
        var tools = legacy(GUEST, null, "tools/list", "{}");
        List<String> names = JsonPath.read(tools.body(), "$.result.tools[*].name");
        assertThat(names).containsExactlyInAnyOrder("list_boards", "list_posts", "search_posts", "read_post");
        assertThat(tools.body()).doesNotContain("resultType");
    }

    @Test
    void theCurrentRevisionIsStatelessWithCheckedHeaders() throws Exception {
        open();
        var discover = modern(GUEST, null, "server/discover", null, null);
        assertThat(discover.statusCode()).as(discover.body()).isEqualTo(200);
        List<String> versions = JsonPath.read(discover.body(), "$.result.supportedVersions");
        assertThat(versions).startsWith("2026-07-28").contains("2025-11-25");
        assertThat((String) JsonPath.read(discover.body(), "$.result.resultType")).isEqualTo("complete");
        assertThat((String) JsonPath.read(discover.body(), "$.result.cacheScope")).isEqualTo("public");

        var body = "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/list\",\"params\":{\"_meta\":"
                + "{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\"}}}";
        var mismatch = post(GUEST, null, body, "MCP-Protocol-Version", "2026-07-28", "Mcp-Method", "tools/call");
        assertThat(mismatch.statusCode()).isEqualTo(400);
        assertThat((Integer) JsonPath.read(mismatch.body(), "$.error.code")).isEqualTo(-32020);

        var unknown = post(GUEST, null, body.replace("2026-07-28", "2099-01-01"), "MCP-Protocol-Version", "2099-01-01",
                "Mcp-Method", "tools/list");
        assertThat(unknown.statusCode()).isEqualTo(400);
        assertThat((Integer) JsonPath.read(unknown.body(), "$.error.code")).isEqualTo(-32022);

        var missing = modern(GUEST, null, "resources/list", null, null);
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat((Integer) JsonPath.read(missing.body(), "$.error.code")).isEqualTo(-32601);

        var encodedName = "=?base64?" + java.util.Base64.getEncoder().encodeToString("list_boards".getBytes()) + "?=";
        var encoded = post(GUEST, null, "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"_meta\":"
                        + "{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\"},\"name\":\"list_boards\",\"arguments\":{}}}",
                "MCP-Protocol-Version", "2026-07-28", "Mcp-Method", "tools/call", "Mcp-Name", encodedName);
        assertThat(encoded.statusCode()).as(encoded.body()).isEqualTo(200);
    }

    @Test
    void streamsPagesOfOtherSitesAndBrokenJsonAreRefused() throws Exception {
        open();
        assertThat(send(request(GUEST).GET()).statusCode()).isEqualTo(405);
        assertThat(send(request(GUEST).DELETE()).statusCode()).isEqualTo(405);
        assertThat(post(GUEST, null, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}",
                HttpHeaders.ORIGIN, "https://evil.example.com").statusCode()).isEqualTo(403);
        var broken = post(GUEST, null, "{nope");
        assertThat(broken.statusCode()).isEqualTo(400);
        assertThat((Integer) JsonPath.read(broken.body(), "$.error.code")).isEqualTo(-32700);
    }

    @Test
    void visitorsReadOpenBoardsOnly() throws Exception {
        open();
        var boards = tool(GUEST, null, "list_boards", "{}");
        assertThat(boards).contains("mcpc_board").doesNotContain("mcpc_closed");

        var posts = tool(GUEST, null, "list_posts", "{\"board\":\"mcpc_board\"}");
        assertThat(posts).contains("엠씨피 첫 글", "엠씨피글쓴이", "/boards/mcpc_board/" + post);

        assertThat(toolError(GUEST, null, "list_posts", "{\"board\":\"mcpc_closed\"}")).contains("AI");
        assertThat(toolError(GUEST, null, "read_post", "{\"board\":\"mcpc_closed\",\"id\":1}")).contains("AI");
        var membersOnly = modern(GUEST, null, "tools/call", "my_posts", "{}");
        assertThat((Integer) JsonPath.read(membersOnly.body(), "$.error.code")).as("members only").isEqualTo(-32602);

        var found = tool(GUEST, null, "search_posts", "{\"query\":\"엠씨피본문\"}");
        assertThat(found).contains("엠씨피 첫 글");
        assertThat(tool(GUEST, null, "search_posts", "{\"query\":\"닫힌본문\"}")).doesNotContain("닫힌 게시판 글");
    }

    @Test
    void aLongPostIsReadInPartsAndItsCommentsInPages() throws Exception {
        open();
        setting("mcp.content_max_chars", "200");
        var writer = member("mcpc-writer");
        var body = "긴글본문 " + "나".repeat(600);
        long longPost = write(writer, board, "엠씨피 긴 글", body);
        var path = "/boards/mcpc_board/" + longPost;
        submitForm(writer, path, path + "/comments", Map.of("content", "긴글 첫 댓글"));
        var read = "{\"board\":\"mcpc_board\",\"id\":" + longPost;

        var first = tool(GUEST, null, "read_post", read + "}");
        String text = JsonPath.read(first, "$.text");
        assertThat(text).hasSize(200).startsWith("긴글본문");
        assertThat((Integer) JsonPath.read(first, "$.parts")).isEqualTo(4);
        assertThat(first).contains("긴글 첫 댓글");

        var last = tool(GUEST, null, "read_post", read + ",\"part\":4}");
        String rest = JsonPath.read(last, "$.text");
        assertThat(rest).hasSize(body.length() - 600);
        assertThat(last).as("later parts leave the comments out").doesNotContain("\"comments\"");
        assertThat(toolError(GUEST, null, "read_post", read + ",\"part\":5}")).contains("4부분");

        setting("mcp.comment_max", "1");
        submitForm(writer, path, path + "/comments", Map.of("content", "긴글 둘째 댓글"));
        var page1 = tool(GUEST, null, "read_post", read + "}");
        assertThat(page1).contains("긴글 첫 댓글").doesNotContain("둘째");
        assertThat((Boolean) JsonPath.read(page1, "$.more_comments")).isTrue();
        var page2 = tool(GUEST, null, "read_post", read + ",\"part\":2,\"comment_page\":2}");
        assertThat(page2).contains("긴글 둘째 댓글").doesNotContain("긴글 첫 댓글");
        assertThat(page2).doesNotContain("more_comments");

        setting("mcp.comment_max", "0");
        assertThat(tool(GUEST, null, "read_post", read + "}")).doesNotContain("긴글 첫 댓글");
    }

    @Test
    void readingThroughMcpIsNotAView() throws Exception {
        open();
        Integer before = jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, post);
        tool(GUEST, null, "read_post", "{\"board\":\"mcpc_board\",\"id\":" + post + "}");
        Integer after = jdbcTemplate.queryForObject("SELECT view_count FROM articles WHERE id = ?", Integer.class, post);
        assertThat(after).isEqualTo(before);
    }

    @Test
    void membersWhoHideFromAiAppsAreLeftOut() throws Exception {
        open();
        var hider = member("mcpc-hider");
        var hidden = write(hider, board, "숨김 회원 글", "숨김본문입니다");
        submitForm(hider, "/boards/mcpc_board/" + post, "/boards/mcpc_board/" + post + "/comments",
                Map.of("content", "숨김 회원 댓글"));
        assertThat(tool(GUEST, null, "list_posts", "{\"board\":\"mcpc_board\"}")).contains("숨김 회원 글");

        var saved = submitForm(hider, "/my/profile", "/my/ai", Map.of("hide", "true"));
        assertThat(location(saved)).isEqualTo("/my/profile?saved#my-ai");
        assertThat(lastAudit("MEMBER_MCP_HIDDEN_UPDATE")).isNotNull();
        try {
            assertThat(tool(GUEST, null, "list_posts", "{\"board\":\"mcpc_board\"}")).doesNotContain("숨김 회원 글");
            assertThat(tool(GUEST, null, "search_posts", "{\"query\":\"숨김본문입니다\"}")).doesNotContain("숨김 회원 글");
            assertThat(toolError(GUEST, null, "read_post", "{\"board\":\"mcpc_board\",\"id\":" + hidden + "}"))
                    .contains("AI");
            var read = tool(GUEST, null, "read_post", "{\"board\":\"mcpc_board\",\"id\":" + post + "}");
            assertThat(read).contains("AI 제외 댓글").doesNotContain("숨김 회원 댓글");
            assertThat(page(hider, "/my/profile")).contains("id=\"ai-hide\"").contains("checked=\"checked\"");
        } finally {
            submitForm(hider, "/my/profile", "/my/ai", Map.of());
        }
        assertThat(tool(GUEST, null, "list_posts", "{\"board\":\"mcpc_board\"}")).contains("숨김 회원 글");
    }

    @Test
    void goingOverTheVisitorLimitIsRefused() throws Exception {
        open();
        setting("mcp.guest_rate_limits", "1분 2");
        setting("mcp.rate_block_minutes", "0");
        assertThat(legacy(GUEST, null, "ping", "{}").statusCode()).isEqualTo(200);
        assertThat(legacy(GUEST, null, "ping", "{}").statusCode()).isEqualTo(200);
        var refused = legacy(GUEST, null, "ping", "{}");
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.headers().firstValue(HttpHeaders.RETRY_AFTER)).isPresent();
        setting("mcp.guest_rate_limits", "");
        assertThat(legacy(GUEST, null, "ping", "{}").statusCode()).isEqualTo(200);
    }

    @Test
    void callsAreCountedByAddressAndBoard() throws Exception {
        open();
        usageCounter.flush();
        long before = calls("ip_address IS NOT NULL AND board_id = " + board.getId());
        tool(GUEST, null, "list_posts", "{\"board\":\"mcpc_board\"}");
        tool(GUEST, null, "read_post", "{\"board\":\"mcpc_board\",\"id\":" + post + "}");
        usageCounter.flush();
        assertThat(calls("ip_address IS NOT NULL AND board_id = " + board.getId())).isEqualTo(before + 2);
    }

    private long calls(String where) {
        Long sum = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(calls), 0) FROM mcp_usage WHERE " + where, Long.class);
        return sum == null ? 0 : sum;
    }
}
