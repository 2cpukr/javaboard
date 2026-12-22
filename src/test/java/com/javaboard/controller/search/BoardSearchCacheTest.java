package com.javaboard.controller.search;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A board search keeps its count and pages for a while (here 2 minutes, off in other tests): asked again, it is not
 * searched again, yet what is written, edited, hidden or deleted on the site shows at once. Usernames start with
 * "brdsc-".
 */
@TestPropertySource(properties = "javaboard.search.count-cache=2m")
class BoardSearchCacheTest extends BoardWebTest {

    private static String search(Board board, String words) {
        return "/boards/" + board.getCode() + "?q=" + URLEncoder.encode(words, StandardCharsets.UTF_8);
    }

    private static String link(Board board, long id) {
        return "/boards/" + board.getCode() + "/" + id;
    }

    @Test
    void aSearchAskedAgainIsReusedUntilThePostsOrCommentsChange() throws Exception {
        members(Map.of("brdsc-writer", "판검색쓴이"));
        var group = openGroup("brdsc_group", "판검색 그룹");
        var board = board(group, "brdsc_open", "판검색 공개", true);
        var other = board(group, "brdsc_other", "판검색 다른", true);
        var writer = member("brdsc-writer");
        long first = write(writer, board, "판검색어 첫 글", "본문");
        long second = write(writer, board, "평범한 둘째 글", "본문");
        var path = search(board, "판검색어");
        assertThat(page(browser(), path)).contains(link(board, first)).doesNotContain(link(board, second));

        // Changed behind the site's back: the kept page answers, reading its posts by id.
        jdbcTemplate.update("UPDATE articles SET title = '판검색어 둘째 글' WHERE id = ?", second);
        jdbcTemplate.update("UPDATE articles SET title = '이름 바뀐 글' WHERE id = ?", first);
        write(writer, other, "판검색어 다른 게시판", "본문");
        assertThat(page(browser(), path)).as("kept: not searched again").contains(link(board, first), "이름 바뀐 글")
                .doesNotContain(link(board, second));
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", first);
        assertThat(page(browser(), path)).as("a kept secret post never shows").doesNotContain(link(board, first));
        assertThat(page(writer, path)).as("another viewer searches for themselves").contains(link(board, second));

        // A new post, a comment, its edit and its deletion are found at once.
        long third = write(writer, board, "판검색어 셋째 글", "본문");
        assertThat(page(browser(), path)).contains(link(board, third), link(board, second));
        var word = search(board, "댓글에만있는말");
        assertThat(page(browser(), word)).doesNotContain(link(board, third));
        long comment = comment(writer, board, third, "댓글에만있는말 하나");
        assertThat(page(browser(), word)).contains(link(board, third));
        submitForm(writer, link(board, third), link(board, third) + "/comments/" + comment + "/edit", Map.of("content", "고친 댓글"));
        assertThat(page(browser(), word)).doesNotContain(link(board, third));

        submitForm(writer, link(board, third), link(board, third) + "/delete", Map.of());
        assertThat(page(browser(), path)).doesNotContain(link(board, third)).contains(link(board, second));
    }

    private long comment(HttpClient member, Board board, long article, String content) throws Exception {
        submitForm(member, link(board, article), link(board, article) + "/comments", Map.of("content", content));
        return jdbcTemplate.queryForObject("SELECT id FROM article_comments WHERE article_id = ? AND content = ?",
                Long.class, article, content);
    }

    @Test
    void theNextPageIsNotCountedAgainAndPagesStayInOrder() throws Exception {
        members(Map.of("brdsc-many", "판검색많이"));
        var board = board(openGroup("brdsc_group2", "판검색 그룹2"), "brdsc_many", "판검색 여럿", true);
        jdbcTemplate.update("UPDATE boards SET page_rows = 5 WHERE id = ?", board.getId());
        var writer = member("brdsc-many");
        for (int i = 11; i <= 21; i++) {
            write(writer, board, "여러쪽검색 " + i, "본문");
        }
        var path = search(board, "여러쪽검색");
        for (int round = 0; round < 2; round++) {
            assertThat(page(browser(), path)).satisfies(inOrder("여러쪽검색 21", "여러쪽검색 20", "여러쪽검색 17"))
                    .doesNotContain("여러쪽검색 16");
            assertThat(page(browser(), path + "&page=2")).satisfies(inOrder("여러쪽검색 16", "여러쪽검색 12"))
                    .doesNotContain("여러쪽검색 17", "여러쪽검색 11");
            assertThat(page(browser(), path + "&page=9")).as("past the end: the last page").contains("여러쪽검색 11")
                    .doesNotContain("여러쪽검색 12");
        }
    }
}
