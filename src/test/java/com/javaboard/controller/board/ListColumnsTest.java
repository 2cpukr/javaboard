package com.javaboard.controller.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.message.Message;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import com.javaboard.support.SqlLog;
import com.javaboard.support.WithSqlCounts;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lists read only what their rows show: a board's list, notices and search, the home page's newest posts, a member's
 * posts, comments and scraps, and the message boxes never load a whole post or message (with its text), only their
 * summaries. A post's page reads no other post. Usernames start with "listcol-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithSqlCounts
class ListColumnsTest extends BoardWebTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Board board;
    private long middle;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("listcol-writer", "목록칸글쓴이", "listcol-other", "목록칸받는이"));
        board = board(openGroup("listcol_group", "목록 칸 그룹"), "listcol_board", "목록 칸 게시판", true);
        var writer = member("listcol-writer");
        write(writer, board, "공지 글", "공지 본문", true);
        write(writer, board, "첫 글", "첫 본문");
        middle = write(writer, board, "가운데 글", "가운데 본문");
        write(writer, board, "끝 글", "끝 본문");
        var path = "/boards/listcol_board/" + middle;
        submitForm(writer, path, path + "/comments", Map.of("content", "목록 칸 댓글"));
        var writerId = Long.valueOf(userId("listcol-writer"));
        var otherId = Long.valueOf(userId("listcol-other"));
        jdbcTemplate.update("INSERT INTO article_scraps (user_id, board_id, article_id, created_at) VALUES (?, ?, ?, ?)",
                writerId, board.getId(), middle, Timestamp.from(Instant.now()));
        for (var to : new Long[]{otherId, writerId}) {
            jdbcTemplate.update("INSERT INTO messages (sender_id, receiver_id, title, content, sender_deleted, sender_kept, "
                    + "receiver_deleted, receiver_kept, from_site, created_at) VALUES (?, ?, ?, ?, false, false, false, false, false, ?)",
                    to.equals(otherId) ? writerId : otherId, to, "목록 칸 쪽지", "쪽지 본문", Timestamp.from(Instant.now()));
        }
    }

    @Test
    void boardListsAndTheirSearchReadNoPostText() throws Exception {
        var writer = member("listcol-writer");
        assertThat(loadsDuring(Article.class, () -> {
            assertThat(page(writer, "/boards/listcol_board")).contains("공지 글", "첫 글", "가운데 글", "끝 글");
            assertThat(page(writer, "/boards/listcol_board?field=TITLE_CONTENT&q=" + enc("가운데")))
                    .contains("가운데 글").doesNotContain("끝 글");
            assertThat(page(writer, "/")).contains("끝 글");
            assertThat(page(writer, "/recent")).contains("끝 글", "공지 글");
        })).isZero();
    }

    /** Its results show a part of the text, so the plain one is read, but never the editor's document of it. */
    @Test
    void theSiteSearchReadsThePlainTextAlone() throws Exception {
        var writer = member("listcol-writer");
        var path = "/search?q=" + enc("가운데");
        var statements = SqlLog.during(() -> assertThat(loadsDuring(Article.class,
                () -> assertThat(page(writer, path)).contains("가운데").contains("본문"))).isZero());
        assertThat(statements).anyMatch(sql -> sql.contains(".content") && sql.contains(" from articles "))
                .noneMatch(sql -> sql.contains("content_doc") && sql.contains(" from articles "));
    }

    @Test
    void thePostPageReadsThePostOnceAndNoOther() throws Exception {
        var writer = member("listcol-writer");
        assertThat(loadsDuring(ArticleSummary.class, () -> assertThat(loadsDuring(Article.class,
                () -> assertThat(page(writer, "/boards/listcol_board/" + middle)).contains("가운데 본문")))
                .as("the post, once").isEqualTo(1))).as("other posts").isZero();
    }

    @Test
    void theMyPageListsReadNoPostText() throws Exception {
        var writer = member("listcol-writer");
        assertThat(loadsDuring(Article.class, () -> {
            assertThat(page(writer, "/my")).contains("가운데 글", "목록 칸 댓글");
            assertThat(page(writer, "/my/articles")).contains("가운데 글");
            assertThat(page(writer, "/my/comments")).contains("목록 칸 댓글", "가운데 글");
            assertThat(page(writer, "/my/scraps")).contains("가운데 글");
            assertThat(page(writer, "/my/scraps?q=" + enc("가운데"))).contains("가운데 글");
        })).isZero();
    }

    @Test
    void theMessageBoxesReadNoMessageText() throws Exception {
        var writer = member("listcol-writer");
        assertThat(loadsDuring(Message.class, () -> {
            assertThat(page(writer, "/messages/inbox")).contains("목록 칸 쪽지");
            assertThat(page(writer, "/messages/sent")).contains("목록 칸 쪽지");
            assertThat(page(writer, "/messages/inbox?field=CONTENT&q=" + enc("쪽지 본문"))).contains("목록 칸 쪽지");
        })).isZero();
    }

    private interface Action {
        void run() throws Exception;
    }

    private long loadsDuring(Class<?> entity, Action action) throws Exception {
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        action.run();
        return statistics.getEntityStatistics(entity.getName()).getLoadCount();
    }

    private static String enc(String text) {
        return java.net.URLEncoder.encode(text, java.nio.charset.StandardCharsets.UTF_8);
    }
}
