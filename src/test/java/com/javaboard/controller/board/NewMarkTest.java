package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.home.HomeCache;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The new-post mark "N": shown on posts (board list, home) and comments while the board's "새 글 표시" hours last
 * (default 24), never when it is 0. Usernames start with "nm-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NewMarkTest extends BoardWebTest {

    /** Rows changed in SQL here bypass the events that clear the home page copy. */
    @Autowired
    private HomeCache homeCache;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("nm-writer", "새글쓴이"));
        board = board(openGroup("nm_group", "새 글 그룹"), "nm_board", "새 글 게시판", true);
    }

    private void markHours(int hours) {
        jdbcTemplate.update("UPDATE boards SET new_mark_hours = ? WHERE id = ?", hours, board.getId());
    }

    private static int marks(String html) {
        return html.split("class=\"fresh-mark", -1).length - 1;
    }

    @Test
    void postsAndCommentsAreMarkedNewForTheBoardsHours() throws Exception {
        var writer = member("nm-writer");
        long id = write(writer, board, "새 글 표시 글", "본문");
        var post = "/boards/nm_board/" + id;
        submitForm(writer, post, post + "/comments", Map.of("content", "새 댓글"));
        assertThat(jdbcTemplate.queryForObject("SELECT new_mark_hours FROM boards WHERE id = ?", Integer.class, board.getId()))
                .as("default").isEqualTo(24);

        assertThat(marks(page(browser(), "/boards/nm_board"))).as("list").isEqualTo(1);
        assertThat(page(browser(), post)).as("the comment, after its time").satisfies(inOrder("새글쓴이", "class=\"fresh-mark", "새 댓글"));
        assertThat(page(browser(), "/")).satisfies(inOrder("새 글 표시 글", "class=\"fresh-mark"));

        // Older than the board's hours: no mark.
        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('HOUR', -3, created_at) WHERE id = ?", id);
        homeCache.evict(board.getId());
        jdbcTemplate.update("UPDATE article_comments SET created_at = DATEADD('HOUR', -3, created_at), "
                + "updated_at = DATEADD('HOUR', -3, updated_at) WHERE article_id = ?", id);
        markHours(2);
        assertThat(marks(page(browser(), "/boards/nm_board"))).isZero();
        assertThat(marks(page(browser(), post))).isZero();
        markHours(5);
        assertThat(marks(page(browser(), "/boards/nm_board"))).isEqualTo(1);
        assertThat(marks(page(browser(), post))).isEqualTo(1);

        // 0 shows no mark at all.
        markHours(0);
        assertThat(marks(page(browser(), "/boards/nm_board"))).isZero();
        assertThat(marks(page(browser(), post))).isZero();
        // Brought back to now, so the home page's recent posts still list it beside other tests' posts.
        jdbcTemplate.update("UPDATE articles SET created_at = DATEADD('HOUR', 3, created_at) WHERE id = ?", id);
        homeCache.evict(board.getId());
        var home = page(browser(), "/");
        var line = home.substring(home.indexOf("새 글 표시 글"));
        assertThat(line.substring(0, line.indexOf("</li>"))).doesNotContain("class=\"fresh-mark");
        markHours(24);
    }
}
