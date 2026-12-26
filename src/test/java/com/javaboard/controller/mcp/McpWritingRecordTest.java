package com.javaboard.controller.mcp;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.mcp.McpClient;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CommentForm;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.comment.CommentService;
import com.javaboard.service.mcp.McpClientService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What is written through an AI app keeps which one, on the post or comment and in the board log, and the app's row
 * outlives its connections; what a member writes on the web has none, and no reader is told. Usernames start with
 * "mcpw-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpWritingRecordTest extends McpTestSupport {

    private static final BoardPermissions WRITER = new BoardPermissions(true, true, true, true, false, true, true, false);

    @Autowired
    private ArticleService articles;

    @Autowired
    private CommentService comments;

    @Autowired
    private McpClientRepository clients;

    @Autowired
    private McpClientService clientService;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("mcpw-writer", "엠씨글쓴이"));
        var group = openGroup("mcpw_group", "엠씨피 기록 그룹");
        board = board(group, "mcpw_free", "엠씨피 기록", true);
    }

    @AfterEach
    void noRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    /** This thread serves a request of the AI app, as {@code AppTokenAuthentication} marks it. */
    private void through(Long clientId) {
        var request = new MockHttpServletRequest("POST", MEMBER);
        request.setAttribute(AppTokenAuthentication.class.getName() + ".MCP_CLIENT", clientId);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private Long app(String name) {
        return clients.save(new McpClient("mcpw-" + name, name, List.of(REDIRECT), "203.0.113.9")).getId();
    }

    private Long writer() {
        return Long.valueOf(userId("mcpw-writer"));
    }

    private Long write(String title) {
        return articles.write(board, writer(), new ArticleForm(title, "에이아이와 함께 쓴 내용", false), WRITER);
    }

    private Long comment(Long article, String text) {
        var form = new CommentForm();
        form.setContent(text);
        return comments.write(board, article, writer(), form, WRITER, false);
    }

    private Long appOf(String table, Long id) {
        return jdbcTemplate.queryForObject("SELECT mcp_client_id FROM " + table + " WHERE id = ?", Long.class, id);
    }

    private Long loggedApp(String action, Long id) {
        return jdbcTemplate.queryForObject("SELECT mcp_client_id FROM board_audit_logs WHERE action = ? AND target_id = ?",
                Long.class, action, String.valueOf(id));
    }

    @Test
    void aPostAndCommentKeepTheAppTheyWereWrittenWithAndReadersAreNotTold() throws Exception {
        var app = app("숨은기록앱");
        through(app);
        var article = write("앱으로 쓴 글");
        var comment = comment(article, "앱으로 쓴 댓글");
        articles.edit(board, article, writer(), new ArticleForm("앱으로 고친 글", "고친 내용", false), WRITER);
        noRequest();

        assertThat(appOf("articles", article)).isEqualTo(app);
        assertThat(appOf("article_comments", comment)).isEqualTo(app);
        assertThat(loggedApp("ARTICLE_CREATE", article)).isEqualTo(app);
        assertThat(loggedApp("COMMENT_CREATE", comment)).isEqualTo(app);
        assertThat(loggedApp("ARTICLE_UPDATE", article)).isEqualTo(app);

        var page = send(request("/boards/mcpw_free/" + article).GET()).body();
        assertThat(page).contains("앱으로 고친 글", "앱으로 쓴 댓글").doesNotContain("숨은기록앱");
        var api = send(request("/api/v1/boards/mcpw_free/articles/" + article).GET());
        assertThat(api.statusCode()).isEqualTo(200);
        assertThat(api.body()).contains("앱으로 고친 글").doesNotContain("숨은기록앱", "mcpClient", "mcp_client");
    }

    @Test
    void whatTheMemberWritesOnTheWebHasNoAppAndAnEditDoesNotChangeWhoWroteIt() {
        var article = write("직접 쓴 글");
        assertThat(appOf("articles", article)).isNull();
        assertThat(loggedApp("ARTICLE_CREATE", article)).isNull();

        var app = app("고치는 앱");
        through(app);
        articles.edit(board, article, writer(), new ArticleForm("직접 쓴 글", "앱이 고친 내용", false), WRITER);
        assertThat(appOf("articles", article)).as("written by hand").isNull();
        assertThat(loggedApp("ARTICLE_UPDATE", article)).as("the log says which app edited it").isEqualTo(app);
    }

    @Test
    void theAppOfAWrittenPostIsKeptWithoutItsAddressAndAnUnusedOneIsDeleted() {
        var used = app("쓴 앱");
        var unused = app("안 쓴 앱");
        through(used);
        write("앱을 남기는 글");
        noRequest();
        jdbcTemplate.update("UPDATE mcp_clients SET created_at = ? WHERE id IN (?, ?)",
                Timestamp.from(Instant.now().minus(Duration.ofDays(30))), used, unused);

        clientService.deleteUnused();

        assertThat(clients.findById(unused)).isEmpty();
        var kept = clients.findById(used).orElseThrow();
        assertThat(kept.getClientName()).isEqualTo("쓴 앱");
        assertThat(kept.getIpAddress()).isEmpty();
    }
}
