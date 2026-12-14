package com.javaboard.controller.board;

import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pages read what every request needs once, with the kept copies on as in production: the boards and their groups
 * come from memory, a signed-in member's account is read once by the session check (the header and the permission
 * check reuse it), the member's groups once, and a post whose comments fit on one page does not count them. Usernames
 * start with "pageq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.board.settings-cache-ttl=60s", "javaboard.acl.rules-cache-ttl=60s"})
class PageQueriesTest extends BoardWebTest {

    private String post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("pageq-writer", "쿼리글쓴이"));
        var board = board(openGroup("pageq_group", "쿼리 그룹"), "pageq_board", "쿼리 게시판", true);
        var writer = member("pageq-writer");
        write(writer, board, "첫 글", "첫 본문");
        post = "/boards/pageq_board/" + write(writer, board, "둘째 글", "둘째 본문");
        submitForm(writer, post, post + "/comments", Map.of("content", "쿼리 댓글"));
    }

    @Test
    void boardsAndTheirGroupsComeFromMemory() throws Exception {
        var visitor = browser();
        for (var path : List.of("/", "/boards/pageq_board", post, "/search?q=%EB%B3%B8%EB%AC%B8")) {
            page(visitor, path);
            var statements = SqlLog.during(() -> page(visitor, path));
            // At most the board itself (its settings) on its pages; never the whole list or the group lookup.
            assertThat(statements.stream().filter(sql -> sql.contains(" from boards ")).count()).as(path).isLessThanOrEqualTo(1);
            assertThat(statements).as(path).noneMatch(sql -> sql.contains(" order by g1_0.sort_order"));
        }
    }

    @Test
    void aSignedInMembersAccountIsReadOnce() throws Exception {
        var writer = member("pageq-writer");
        for (var path : List.of("/", "/boards/pageq_board", post, "/my/articles")) {
            page(writer, path);
            var statements = SqlLog.during(() -> page(writer, path));
            assertThat(statements).as(path).noneMatch(sql -> sql.contains("u1_0.failed_login_count"));
            assertThat(statements.stream().filter(sql -> sql.contains("password_hash")).count()).as(path).isEqualTo(1);
            assertThat(statements.stream().filter(sql -> sql.contains("user_group_members")).count()).as(path).isEqualTo(1);
        }
    }

    @Test
    void anAppRequestReadsItsAccountOnceWithoutTheWholeRow() throws Exception {
        var token = appToken("pageq-writer", PASSWORD);
        var path = "/api/v1/boards/pageq_board/articles";
        assertThat(appCall("GET", path, token, null).statusCode()).isEqualTo(200);
        var statements = SqlLog.during(() -> appCall("GET", path, token, null));
        assertThat(statements).noneMatch(sql -> sql.contains("u1_0.failed_login_count"));
        assertThat(statements.stream().filter(sql -> sql.contains("password_hash")).count()).isEqualTo(1);
    }

    @Test
    void aPostWhoseCommentsFitOnOnePageDoesNotCountThem() throws Exception {
        var visitor = browser();
        page(visitor, post);
        var statements = SqlLog.during(() -> page(visitor, post));
        assertThat(statements).noneMatch(sql -> sql.startsWith("select count(") && sql.contains("article_comments"));
        // The post's author also wrote the comment: names are read once.
        assertThat(statements.stream().filter(sql -> sql.contains("up1_0.nickname")).count()).isEqualTo(1);
        assertThat(page(visitor, post)).contains("쿼리 댓글");
    }
}
