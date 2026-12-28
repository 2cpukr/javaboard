package com.javaboard.controller.site;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.popular.PopularHomeArticles;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a phone's row of board names holds and leads to (BoardStrip): the boards the visitor may list, 인기 ({@code /popular})
 * only while they have a popular post to see, and 글쓰기 over every board ({@code /write}). Usernames start with "ptw-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PhoneTopWebTest extends BoardWebTest {

    private static final String POPULAR = "href=\"/popular\"";

    @Autowired
    private PopularHomeArticles popular;

    @Autowired
    private ArticleRepository articles;

    private Board open;
    private Board closed;

    @BeforeAll
    void seed() {
        members(Map.of("ptw-writer", "꼭대기줄회원"));
        open = board(openGroup("ptw_group", "꼭대기줄 그룹"), "ptw_free", "꼭대기줄 자유", true);
        var quiet = groupRepository.save(new BoardGroup("ptw_quiet", "읽기만 하는 그룹", 0, true));
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            allow("BOARD_GROUP", quiet.getId(), permission, AclSubjectType.LEVEL, "1");
        }
        board(quiet, "ptw_read", "꼭대기줄 읽기만", true);
        closed = board(groupRepository.save(new BoardGroup("ptw_closed", "닫힌 줄", 0, true)), "ptw_closed", "꼭대기줄 닫힘", true);
    }

    @AfterEach
    void asItWas() {
        siteSettings().put(HomeLayout.ROWS, "");
        jdbcTemplate.update("DELETE FROM popular_articles");
        popular.clear();
    }

    private static String strip(String page) {
        int from = page.indexOf("id=\"board-strip\"");
        return from < 0 ? "" : page.substring(from, page.indexOf("</nav>", from));
    }

    private void makePopular(Board board, long article) {
        var now = Timestamp.from(Instant.now());
        jdbcTemplate.update("INSERT INTO popular_articles (article_id, board_id, reason, created_at, updated_at) VALUES (?, ?, 'VIEW', ?, ?)",
                article, board.getId(), now, now);
        popular.clear();
    }

    @Test
    void theRowHoldsTheBoardsTheVisitorMayListOverListsOnly() throws Exception {
        var writer = member("ptw-writer");
        long post = write(writer, open, "줄 아래의 글", "본문");
        var visitor = browser();
        for (var address : new String[]{"/", "/recent", "/popular", "/boards/ptw_free"}) {
            assertThat(strip(page(visitor, address))).as(address)
                    .contains(">최근</a>", ">꼭대기줄 자유</a>", ">꼭대기줄 읽기만</a>").doesNotContain("꼭대기줄 닫힘")
                    .containsOnlyOnce("aria-current=\"page\"");
        }
        assertThat(strip(page(visitor, "/boards/ptw_free"))).contains("href=\"/boards/ptw_free\" aria-current=\"page\"");
        for (var address : new String[]{"/boards/ptw_free/" + post, "/search", "/login"}) {
            assertThat(strip(page(visitor, address))).as(address).isEmpty();
        }

        // A home page arranged without the newest posts: 최근 has them on their own page.
        siteSettings().put(HomeLayout.ROWS, "popular");
        assertThat(strip(page(visitor, "/popular"))).contains("href=\"/recent\"");
    }

    @Test
    void popularIsThereOnlyWithAPostTheVisitorMaySee() throws Exception {
        jdbcTemplate.update("DELETE FROM popular_articles");
        popular.clear();
        var writer = member("ptw-writer");
        long post = write(writer, open, "꼭대기줄 인기글", "본문");
        assertThat(strip(page(writer, "/"))).as("none yet").doesNotContain(POPULAR);
        assertThat(page(writer, "/popular")).contains("게시물이 없습니다.");

        long hidden = transactionTemplate.execute(status -> {
            var author = userRepository.findByUsername("ptw-writer").orElseThrow();
            var saved = Article.post(closed, author, "닫힌 인기글", "본문", false);
            articles.saveAndFlush(saved);
            saved.startThread();
            return saved.getId();
        });
        makePopular(closed, hidden);
        assertThat(strip(page(writer, "/"))).as("one on a board that is closed to them").doesNotContain(POPULAR);
        assertThat(page(writer, "/popular")).doesNotContain("닫힌 인기글");

        makePopular(open, post);
        assertThat(strip(page(browser(), "/"))).contains(POPULAR);
        assertThat(page(browser(), "/popular")).contains("꼭대기줄 인기글").doesNotContain("닫힌 인기글");
    }

    @Test
    void writingOverEveryBoardAsksWhereFirstAndOnlyAMember() throws Exception {
        assertThat(location(get(browser(), "/write"))).contains("/login");
        var home = page(browser(), "/");
        assertThat(home.substring(0, home.indexOf("id=\"board-strip\""))).doesNotContain("href=\"/write\"");

        var writer = member("ptw-writer");
        assertThat(page(writer, "/")).contains("href=\"/write\"");
        var places = page(writer, "/write");
        assertThat(places.substring(places.indexOf("<main"), places.indexOf("</main>")))
                .satisfies(inOrder("어느 게시판에 쓸까요?", "꼭대기줄 그룹", "href=\"/boards/ptw_free/write\"", "꼭대기줄 자유"))
                .doesNotContain("꼭대기줄 읽기만", "꼭대기줄 닫힘");
    }
}
