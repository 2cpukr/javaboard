package com.javaboard.controller.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.TestPropertySource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * How many queries each MCP call runs, with the kept copies on as in production (settings, boards, permission rules,
 * members hidden from AI apps): the handshake, the tool list and the board list run none, and each other tool a small
 * fixed number (a member's call two more: the token with its account, the member's groups). The numbers are printed
 * for the work log. Usernames start with "mcpq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.mcp.settings-cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s",
        "javaboard.acl.rules-cache-ttl=60s", "javaboard.site.time-zone-cache-ttl=60s",
        "javaboard.site.language-cache-ttl=60s", "javaboard.search.settings-cache-ttl=60s",
        "javaboard.member.settings-cache-ttl=60s", "javaboard.app.settings-cache-ttl=60s",
        "javaboard.point.settings-cache-ttl=60s", "javaboard.bot-block.cache-ttl=60s",
        "javaboard.turnstile.cache-ttl=60s", "javaboard.presence.settings-cache-ttl=60s",
        "javaboard.visit.settings-cache-ttl=60s", "javaboard.otp.settings-cache-ttl=60s",
        "javaboard.agent-stats.settings-cache-ttl=60s", "javaboard.social.settings-cache-ttl=60s",
        "javaboard.security.login.settings-cache-ttl=60s"})
class McpQueriesTest extends McpTestSupport {

    private long post;
    private String token;

    @BeforeAll
    void seed() throws Exception {
        open();
        members(Map.of("mcpq-writer", "쿼리엠씨피", "mcpq-commenter", "쿼리댓글이"));
        Board board = board(openGroup("mcpq_group", "쿼리 엠씨피 그룹"), "mcpq_board", "쿼리 엠씨피 게시판", true);
        var writer = member("mcpq-writer");
        for (int i = 0; i < 3; i++) {
            write(writer, board, "쿼리 글 " + i, "쿼리본문 내용 " + i);
        }
        post = write(writer, board, "댓글 많은 글", "쿼리본문 댓글");
        var commenter = member("mcpq-commenter");
        for (int i = 0; i < 3; i++) {
            submitForm(i % 2 == 0 ? writer : commenter, "/boards/mcpq_board/" + post,
                    "/boards/mcpq_board/" + post + "/comments", Map.of("content", "쿼리 댓글 " + i));
        }
        token = accessToken("mcpq-writer", "쿼리 앱");
    }

    /** The connector stays open for the whole class (the settings are kept for a minute here). */
    @Override
    void putSettingsBack() {
    }

    @AfterAll
    void close() {
        super.putSettingsBack();
    }

    private int queries(String path, String token, String tool, String arguments) throws Exception {
        tool(path, token, tool, arguments);
        var statements = SqlLog.during(() -> tool(path, token, tool, arguments));
        System.out.println("MCP queries " + path + " " + tool + ": " + statements.size());
        statements.forEach(sql -> System.out.println("    " + sql));
        return statements.size();
    }

    @Test
    void theHandshakeAndToolListRunNoQueries() throws Exception {
        for (var method : List.of("server/discover", "tools/list")) {
            modern(GUEST, null, method, null, null);
            var statements = SqlLog.during(() -> modern(GUEST, null, method, null, null));
            assertThat(statements).as(method).isEmpty();
        }
    }

    @Test
    void eachToolRunsAFewQueries() throws Exception {
        var counts = new LinkedHashMap<String, Integer>();
        counts.put("guest list_boards", queries(GUEST, null, "list_boards", "{}"));
        counts.put("guest list_posts", queries(GUEST, null, "list_posts", "{\"board\":\"mcpq_board\"}"));
        counts.put("guest search_posts", queries(GUEST, null, "search_posts", "{\"query\":\"쿼리본문\"}"));
        counts.put("guest read_post", queries(GUEST, null, "read_post", "{\"board\":\"mcpq_board\",\"id\":" + post + "}"));
        counts.put("member list_boards", queries(MEMBER, token, "list_boards", "{}"));
        counts.put("member list_posts", queries(MEMBER, token, "list_posts", "{\"board\":\"mcpq_board\"}"));
        counts.put("member search_posts", queries(MEMBER, token, "search_posts", "{\"query\":\"쿼리본문\"}"));
        counts.put("member read_post", queries(MEMBER, token, "read_post", "{\"board\":\"mcpq_board\",\"id\":" + post + "}"));
        counts.put("member my_posts", queries(MEMBER, token, "my_posts", "{}"));
        counts.put("member my_notifications", queries(MEMBER, token, "my_notifications", "{}"));
        System.out.println("MCP query counts: " + counts);
        // A member's request adds two: the token with its account (one query) and the member's groups.
        assertThat(counts).containsAllEntriesOf(Map.of("guest list_boards", 0, "guest list_posts", 4,
                "guest search_posts", 4, "guest read_post", 6, "member list_boards", 2, "member list_posts", 6,
                "member search_posts", 5, "member read_post", 8, "member my_posts", 4, "member my_notifications", 5));
    }
}
