package com.javaboard.controller.board;

import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A post's text is read only where it is shown: opening a post checks it without the text, a visitor's page kept a
 * few seconds is drawn without reading the post again, and a member's page reads it once. Usernames start with
 * "ptext-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.board.visitor-cache=true"})
class PostTextQueriesTest extends BoardWebTest {

    private String post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("ptext-writer", "본문글쓴이"));
        var board = board(openGroup("ptext_group", "본문 그룹"), "ptext_board", "본문 게시판", true);
        post = "/boards/ptext_board/" + write(member("ptext-writer"), board, "본문 확인 글", "긴 본문이라고 칩시다");
    }

    /** Statements that read a post's text (the articles table's content column). */
    private static long textReads(java.util.List<String> statements) {
        return statements.stream().filter(sql -> sql.contains(" from articles ") && sql.contains(".content")).count();
    }

    @Test
    void aVisitorsKeptPageDoesNotReadThePostsText() throws Exception {
        var visitor = browser();
        assertThat(page(visitor, post)).contains("긴 본문이라고 칩시다");
        var statements = SqlLog.during(() -> assertThat(page(visitor, post)).contains("긴 본문이라고 칩시다"));
        assertThat(textReads(statements)).isZero();
    }

    @Test
    void aMembersPageReadsThePostsTextOnce() throws Exception {
        var writer = member("ptext-writer");
        page(writer, post);
        var statements = SqlLog.during(() -> assertThat(page(writer, post)).contains("긴 본문이라고 칩시다"));
        assertThat(textReads(statements)).isEqualTo(1);
    }
}
