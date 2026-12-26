package com.javaboard.controller.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A collection costs the same however many posts it has, and never reads their whole text. Usernames start with "pcq-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog",
        "javaboard.settings.cache-ttl=60s", "javaboard.board.settings-cache-ttl=60s", "javaboard.acl.rules-cache-ttl=60s"})
class PostCollectionQueriesTest extends CollectionWebTest {

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("pcq-writer", "모음쿼리쓴이"));
        board = collected(openGroup("pcq_group", "모음 쿼리 그룹"), "pcq_board", "모음 쿼리 게시판");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    @Test
    void morePostsRunNoMoreStatements() throws Exception {
        var writer = member("pcq-writer");
        add(writer, 2);
        open(writer, true);
        var address = address("pcq-writer");
        page(browser(), address);
        int visitor = statements(browser(), address);
        int manage = statements(writer, MINE);
        int find = statements(writer, MINE + "/add");
        int look = statements(writer, LOOK);
        add(writer, 6);

        assertThat(statements(browser(), address)).isLessThanOrEqualTo(visitor);
        assertThat(statements(writer, MINE)).isLessThanOrEqualTo(manage);
        assertThat(statements(writer, MINE + "/add")).isLessThanOrEqualTo(find);
        assertThat(statements(writer, LOOK)).isLessThanOrEqualTo(look);
        assertThat(SqlLog.during(() -> page(browser(), address))).as("the start of the text only")
                .noneMatch(sql -> sql.contains("content_doc") && sql.contains("articles"));
    }

    private void add(HttpClient writer, int count) throws Exception {
        for (int i = 0; i < count; i++) {
            put(writer, board, write(writer, board, "쿼리 글 " + i, "쿼리 본문"));
        }
    }

    /** The fewest of a few loads: background jobs run too. */
    private int statements(HttpClient client, String path) throws Exception {
        int fewest = Integer.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            fewest = Math.min(fewest, SqlLog.during(() -> page(client, path)).size());
        }
        return fewest;
    }
}
