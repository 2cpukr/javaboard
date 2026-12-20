package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.board.HomeCache;
import com.javaboard.service.board.HomeLayout;
import com.javaboard.support.SqlLog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The home page reads only what it shows, and a change reads again only what it touched (design review 03): a comment
 * keeps the kept posts (B1), a new post reads its own board alone (R02), placed widgets are built alone and may come
 * from anywhere in the menu (R01). Usernames start with "homeq-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog")
class HomeQueriesTest extends BoardWebTest {

    @Autowired
    private SiteSettingRepository settings;

    @Autowired
    private HomeCache homeCache;

    private final List<Board> boards = new ArrayList<>();
    private String post;

    @BeforeAll
    void seed() throws Exception {
        members(Map.of("homeq-writer", "홈쿼리글쓴이"));
        var group = openGroup("homeq_group", "홈 쿼리 그룹");
        // More boards than the default home page's widgets (12), so the last one is beyond them.
        for (int i = 1; i <= 14; i++) {
            boards.add(board(group, "homeq_" + "abcdefghijklmn".charAt(i - 1), "홈쿼리게시판" + i, true));
        }
        var writer = member("homeq-writer");
        write(writer, boards.get(0), "첫 게시판 글", "본문");
        post = "/boards/homeq_a/" + write(writer, boards.get(0), "댓글 받을 글", "본문");
        write(writer, boards.get(13), "마지막 게시판 글", "본문");
    }

    @AfterEach
    void defaultHome() {
        set(HomeLayout.LEFT, "");
        set(HomeLayout.RIGHT, "");
    }

    private void set(String key, String value) {
        var setting = settings.findById(key).orElseGet(() -> new SiteSetting(key, value, "STRING", null));
        setting.setSettingValue(value);
        settings.save(setting);
    }

    /** The statements that read a board's newest posts (ArticleSummaryRepository.findRecent). */
    private static long newestReads(List<String> statements) {
        return statements.stream().filter(sql -> sql.contains(" from articles ") && sql.contains(" desc")).count();
    }

    /** The page's own content (the side menu lists every board). */
    private static String content(String page) {
        return page.substring(page.indexOf("<main id=\"content\""), page.indexOf("</main>"));
    }

    @Test
    void aCommentKeepsTheKeptPosts() throws Exception {
        var visitor = browser();
        page(visitor, "/");
        submitForm(member("homeq-writer"), post, post + "/comments", Map.of("content", "홈 쿼리 댓글"));

        var statements = SqlLog.during(() -> page(visitor, "/"));
        assertThat(newestReads(statements)).as(String.join("\n", statements)).isZero();
    }

    @Test
    void aNewPostReadsItsOwnBoardAlone() throws Exception {
        var visitor = browser();
        page(visitor, "/");
        write(member("homeq-writer"), boards.get(1), "둘째 게시판 새 글", "본문");

        var statements = SqlLog.during(() -> page(visitor, "/"));
        assertThat(newestReads(statements)).as(String.join("\n", statements)).isEqualTo(1);
        assertThat(page(visitor, "/")).contains("둘째 게시판 새 글");
    }

    @Test
    void aPlacedWidgetIsBuiltAloneWhereverItsBoardIsInTheMenu() throws Exception {
        set(HomeLayout.LEFT, "homeq_n");
        boards.forEach(board -> homeCache.evict(board.getId()));
        var visitor = browser();

        var statements = SqlLog.during(() -> page(visitor, "/"));
        assertThat(newestReads(statements)).as(String.join("\n", statements)).isEqualTo(1);
        var home = content(page(visitor, "/"));
        assertThat(home).contains("id=\"home-columns\"", "/boards/homeq_n\"", "마지막 게시판 글")
                .doesNotContain("id=\"recent-posts\"", "/boards/homeq_a\"");
    }

    @Test
    void theDefaultHomePageKeepsTheFirstTwelveWidgets() throws Exception {
        var home = content(page(browser(), "/"));
        assertThat(home).contains("id=\"recent-posts\"", "/boards/homeq_l\"").doesNotContain("/boards/homeq_m\"");
    }
}
