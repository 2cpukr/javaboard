package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.popular.PopularHomeArticles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The home page's 인기글 widget ({@code popular} in home.left/right): only when placed, the popular posts of every
 * board the viewer may see, newest registration first, without blocked ones or posts made a notice or secret after
 * they became popular. Usernames start with "phw-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PopularHomeWidgetTest extends BoardWebTest {

    @Autowired
    private PopularHomeArticles popular;
    @Autowired
    private com.javaboard.repository.board.ArticleRepository articleRepository;

    private Board open;
    private Board closed;

    @BeforeAll
    void seed() {
        members(Map.of("phw-writer", "인기위젯글쓴이"));
        open = board(openGroup("phw_group", "인기 그룹"), "phw_free", "인기 자유", true);
        // A board nobody but its manager may list or read.
        closed = board(groupRepository.save(new com.javaboard.domain.board.BoardGroup("phw_closed", "닫힌 그룹", 0, true)),
                "phw_secret", "닫힌 게시판", true);
    }

    @AfterEach
    void defaultHome() {
        set(HomeLayout.LEFT, "");
        popular.clear();
    }

    private void set(String key, String value) {
        siteSettings().put(key, value);
    }

    private void makePopular(Board board, long article, int minutesAgo, boolean blocked) {
        var at = Instant.now().minusSeconds(minutesAgo * 60L);
        jdbcTemplate.update("INSERT INTO popular_articles (article_id, board_id, reason, blocked_at, created_at, updated_at) "
                + "VALUES (?, ?, 'VIEW', ?, ?, ?)", article, board.getId(), blocked ? java.sql.Timestamp.from(at) : null,
                java.sql.Timestamp.from(at), java.sql.Timestamp.from(at));
    }

    private static String content(String page) {
        return page.substring(page.indexOf("<main id=\"content\""), page.indexOf("</main>"));
    }

    @Test
    void placedPopularPostsShowNewestFirstWithoutBlockedNoticeOrSecretOnes() throws Exception {
        var writer = member("phw-writer");
        long older = write(writer, open, "오래된인기글", "본문");
        long newer = write(writer, open, "새인기글", "본문");
        long blocked = write(writer, open, "막힌인기글", "본문");
        long secret = write(writer, open, "비밀로바뀐인기글", "본문");
        long notice = write(writer, open, "공지로바뀐인기글", "본문");
        write(writer, open, "그냥글입니다", "본문");
        long hidden = transactionTemplate.execute(status -> {
            var author = userRepository.findByUsername("phw-writer").orElseThrow();
            var saved = articleRepository.saveAndFlush(com.javaboard.domain.board.Article.post(closed, author, "닫힌인기글", "본문", false));
            saved.startThread();
            return saved.getId();
        });
        makePopular(open, older, 30, false);
        makePopular(open, newer, 10, false);
        makePopular(open, blocked, 5, true);
        makePopular(open, secret, 4, false);
        makePopular(open, notice, 3, false);
        makePopular(closed, hidden, 2, false);
        jdbcTemplate.update("UPDATE articles SET is_secret = true WHERE id = ?", secret);
        jdbcTemplate.update("UPDATE articles SET is_notice = true WHERE id = ?", notice);

        // Popular posts other test classes left would take the places counted below.
        jdbcTemplate.update("DELETE FROM popular_articles WHERE board_id NOT IN (?, ?)", open.getId(), closed.getId());

        assertThat(content(page(writer, "/"))).as("not placed").doesNotContain("id=\"popular-posts\"");

        set(HomeLayout.LEFT, "popular\nrecent");
        popular.clear();
        var home = content(page(writer, "/"));
        assertThat(home).contains("id=\"popular-posts\"", ">인기글</h2>", "id=\"recent-posts\"")
                .satisfies(inOrder("id=\"popular-posts\"", "새인기글", "오래된인기글", "id=\"recent-posts\""));
        var widget = home.substring(home.indexOf("id=\"popular-posts\""), home.indexOf("id=\"recent-posts\""));
        assertThat(widget).doesNotContain("막힌인기글", "비밀로바뀐인기글", "공지로바뀐인기글", "그냥글입니다", "닫힌인기글");

        set(HomeLayout.LEFT, "popular 1");
        assertThat(content(page(writer, "/"))).as("as many as its number").contains("새인기글").doesNotContain("오래된인기글");
    }
}
