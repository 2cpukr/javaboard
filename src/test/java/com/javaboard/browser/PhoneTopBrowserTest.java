package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.popular.PopularHomeArticles;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The top of a phone in headless Chromium (fragments/phone-top, phone-top.css, user decision 2026-12-28): the row of board
 * names over every list, 검색 and 글쓰기 at the end of the logo's line, the board's name with 목록 and 검색 over a post, the banner over them, and how
 * they go and come back with the bar at the bottom. Usernames start with "browser-top-", board codes with "btp_".
 */
@BrowserTest
class PhoneTopBrowserTest extends BrowserTestSupport {

    private static final String WRITER = "browser-top-writer";
    private static final String ADMIN = "browser-top-admin";
    private static final String PASSWORD = "Br0wser!top";
    private static final String TALK = "/boards/btp_talk";
    private static final String LAST = "/boards/btp_last";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PopularHomeArticles popular;

    private long post;

    @BeforeAll
    void seed() {
        var writer = members().member(WRITER, PASSWORD, "꼭대기회원");
        post = transactionTemplate.execute(status -> {
            var group = new BoardGroup("btp_group", "꼭대기 그룹", 0, true);
            entityManager.persist(group);
            for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1", AclPermission.WRITE, "2", AclPermission.COMMENT, "2").entrySet()) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(),
                        AclSubjectType.LEVEL, rule.getValue()));
            }
            var talk = board(group, "btp_talk", "꼭대기 게시판");
            for (var name : List.of("하드웨어", "네트워크", "가상화", "서버 자랑")) {
                board(group, "btp_more" + name.hashCode(), name);
            }
            var last = board(group, "btp_last", "맨 끝 게시판");
            for (int i = 1; i <= 30; i++) {
                var row = Article.post(talk, writer, "이어지는 글 " + i, "본문", false);
                entityManager.persist(row);
                row.startThread();
            }
            var other = Article.post(last, writer, "끝 게시판의 글", "본문", false);
            entityManager.persist(other);
            other.startThread();
            var article = Article.post(talk, writer, "추천이 많은 긴 글", "한 줄씩 길게 이어지는 글입니다.\n".repeat(200), false);
            entityManager.persist(article);
            article.startThread();
            return article.getId();
        });
        jdbcTemplate.update("UPDATE articles SET recommend_count = 14 WHERE id = ?", post);
        var now = Timestamp.from(Instant.now());
        jdbcTemplate.update("INSERT INTO popular_articles (article_id, board_id, reason, created_at, updated_at) "
                + "SELECT id, board_id, 'RECOMMEND', ?, ? FROM articles WHERE id = ?", now, now, post);
        popular.clear();
    }

    @AfterAll
    void forget() {
        jdbcTemplate.update("DELETE FROM popular_articles WHERE article_id = ?", post);
        popular.clear();
    }

    private Board board(BoardGroup group, String code, String name) {
        var board = new Board(group, code, new BoardSettings(name, null, 20, DeletedCommentDisplay.SHOW_TEXT, 0, true,
                new BoardVoting(true, false, false)));
        entityManager.persist(board);
        return board;
    }

    private void open(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 740).setIsMobile(width < 1024).setHasTouch(width < 1024));
    }

    private Locator strip() {
        return page.locator("#board-strip");
    }

    private Locator tool(String name) {
        return page.locator(".top-tools .top-tool[aria-label='" + name + "']");
    }

    private void pull(int by) {
        page.mouse().move(150, 400);
        page.mouse().wheel(0, by);
    }

    private void expectTopAt(String part, double top) {
        page.waitForFunction("([part, top]) => Math.abs(document.querySelector(part).getBoundingClientRect().top - top) < 1", List.of(part, top));
    }

    @ParameterizedTest
    @ValueSource(ints = {320, 360, 820})
    void theRowOfNamesLeadsFromListToListAndMarksWhereTheReaderIs(int width) {
        open(width);
        page.navigate("/");
        assertThat(page.locator("#site-header")).isVisible();
        assertThat(strip().locator("[aria-current]")).hasText("최근");
        assertThat(tool("글쓰기")).hasCount(0); // A visitor.
        expectNoSidewaysScroll("home " + width);

        strip().getByText("인기").click();
        page.waitForURL("**/popular");
        assertThat(strip().locator("[aria-current]")).hasText("인기");
        var row = page.locator("#post-" + post);
        assertThat(row).containsText("추천이 많은 긴 글");
        if (width < 768) {
            assertThat(row.locator(".row-votes")).hasText("추천 14");
        }
        assertThat(page.locator("#phone-bar [aria-current]")).hasText("홈");
        expectNoSidewaysScroll("popular " + width);
        screenshot("phone-top-popular-" + width);

        strip().getByText("맨 끝 게시판").click();
        page.waitForURL("**" + LAST);
        var here = strip().locator("[aria-current]");
        assertThat(here).hasText("맨 끝 게시판");
        assertThat(here).isInViewport();
        // Under the row come the posts, without the board's name once more.
        var box = strip().boundingBox();
        assertThat(page.locator(".board-list-paper").boundingBox().y).as("the list").isCloseTo(box.y + box.height, within(1.5));
        assertThat(page.locator("h1")).hasText("맨 끝 게시판");
        expectNoSidewaysScroll("list " + width);
        screenshot("phone-top-list-" + width);
    }

    @Test
    void itGoesAndComesBackWithTheBarAtTheBottom() {
        open(360);
        page.navigate(TALK);
        double names = strip().boundingBox().y;
        assertThat(names).isCloseTo(48, within(1.0));
        pull(600);
        expectTopAt("#board-strip", names - 91);
        pull(-60);
        expectTopAt("#board-strip", names);
        screenshot("phone-top-back");
    }

    @Test
    void onABoardTheSearchIsTheBoardsAndElsewhereTheSites() {
        open(360);
        page.navigate(TALK);
        assertThat(page.locator(".board-list-box > header .search-open")).isHidden();
        pull(400);
        pull(-60);
        expectTopAt("#board-strip", 48);
        tool("검색").click();
        assertThat(page.locator("#search-query")).isFocused();
        assertThat(page.locator("#search-query")).isInViewport();
        expectNoSidewaysScroll("search of a board");
        screenshot("phone-top-search");
        tool("검색").click();
        assertThat(page.locator("#search-fold")).isHidden();
        tool("검색").click();
        page.locator("#search-query").fill("이어지는 글 30");
        page.keyboard().press("Enter");
        var found = page.locator(".board-list-box .search-result");
        assertThat(found).isVisible();
        assertThat(page.locator(".article-row")).hasCount(1);
        screenshot("phone-top-found");

        page.navigate("/popular");
        tool("검색").click();
        page.waitForURL("**/search");
    }

    @Test
    void thePenIsTheBoardsOrAsksWhereToWrite() {
        open(360);
        signInAs(WRITER, PASSWORD);
        page.navigate(TALK);
        tool("글쓰기").click();
        page.waitForURL("**" + TALK + "/write");
        page.navigate("/");
        tool("글쓰기").click();
        page.waitForURL("**/write");
        assertThat(page.locator(".page-name")).hasText("어느 게시판에 쓸까요?");
        expectNoSidewaysScroll("where to write");
        screenshot("phone-top-write-place");
        page.locator(".write-places").getByText("맨 끝 게시판").click();
        page.waitForURL("**" + LAST + "/write");
    }

    @Test
    void overAPostStandTheBoardsNameAndTheWayBackToTheListTheReaderCameFrom() {
        open(360);
        page.navigate("/popular");
        page.locator("#post-" + post + " a").first().click();
        page.waitForURL("**" + TALK + "/" + post);
        assertThat(page.locator("#site-header")).isHidden();
        assertThat(strip()).hasCount(0);
        var name = page.locator(".board-name-link");
        assertThat(name).hasText("꼭대기 게시판");
        var back = page.locator(".post-top .top-tool[aria-label='목록']");
        assertThat(back).isInViewport();
        expectNoSidewaysScroll("post");
        screenshot("phone-top-post");
        pull(1500);
        expectTopAt(".board-name-link", -44);
        pull(-60);
        expectTopAt(".board-name-link", 0);
        expectTopAt(".post-top", 0);
        back.click();
        page.waitForURL("**/popular#post-" + post);

        // Opened from anywhere else it is the board's list.
        page.navigate(TALK + "/" + post);
        name.click();
        page.waitForURL("**" + TALK);
    }

    /** Between the names and the posts it was in the way (user decision 2026-12-29). */
    @Test
    void theBannerStandsUnderTheLogoOrOverAPostsBoardNameAndGoesByWithThePage() throws Exception {
        members().admin(ADMIN, PASSWORD, AdminRole.SUPER_ADMIN);
        var group = sendJson("POST", "/api/admin/banner-groups", ADMIN, PASSWORD,
                "{\"code\":\"browser_top\",\"name\":\"꼭대기 배너\",\"slots\":[\"HOME_TOP\",\"BOARD_TOP\",\"ARTICLE_TOP\"],\"active\":true}");
        assertThat(group.statusCode()).as(group.body()).isEqualTo(201);
        var image = JsonPath.<String>read(uploadFile("/api/admin/banners/images", ADMIN, PASSWORD, "top.png", "image/png", wideImage()).body(), "$.imageFile");
        var banner = sendJson("POST", "/api/admin/banners", ADMIN, PASSWORD, """
                {"groupIds":[%d],"name":"꼭대기","type":"IMAGE","device":"ALL","imageFile":"%s","imageAlt":"꼭대기 배너","linkUrl":"https://example.com/",
                 "sortOrder":0,"active":true}""".formatted(JsonPath.<Integer>read(group.body(), "$.id"), image));
        assertThat(banner.statusCode()).as(banner.body()).isEqualTo(201);
        try {
            openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                    .setUserAgent("Mozilla/5.0 (Linux; Android 15) Chrome/131.0 Mobile Safari/537.36"));
            for (var address : List.of("/", "/recent", "/popular", TALK)) {
                page.navigate(address);
                var shown = page.locator(".site-slot");
                assertThat(shown).hasCount(1);
                var box = shown.boundingBox();
                assertThat(box.y).as("under the logo of " + address).isCloseTo(48, within(1.0));
                assertThat(strip().boundingBox().y).as("the names of " + address).isCloseTo(box.y + box.height, within(1.0));
                expectNoSidewaysScroll("banner on " + address);
            }
            screenshot("phone-top-banner");
            // Read on, it all goes; pulled back a little, the logo, its tools and the names come without the banner.
            pull(600);
            expectTopAt("#board-strip", -43);
            pull(-60);
            expectTopAt("#board-strip", 48);
            expectTopAt("#site-header", 0);
            assertThat(tool("검색")).isInViewport();
            assertThat(page.locator(".site-slot")).not().isInViewport();

            page.navigate(TALK + "/" + post);
            var over = page.locator(".site-slot[data-slot=ARTICLE_TOP]").boundingBox();
            var name = page.locator(".board-name-link").boundingBox();
            assertThat(over.y + over.height).as("over the board's name").isLessThanOrEqualTo(name.y);
            assertThat(page.locator(".post-top").boundingBox().y).as("목록 and 검색 on its line").isCloseTo(name.y, within(1.0));
            screenshot("phone-top-banner-post");
            pull(1500);
            expectTopAt(".board-name-link", -44);
            pull(-60);
            expectTopAt(".board-name-link", 0);

            // A computer has it over the list, as before.
            open(1280);
            page.navigate(TALK);
            assertThat(page.locator("#content > .site-slot")).isVisible();
            assertThat(page.locator(".site-slot")).hasCount(1);
        } finally {
            // Through the site, so that it is not shown from memory any more.
            sendJson("DELETE", "/api/admin/banners/" + JsonPath.<Integer>read(banner.body(), "$.id"), ADMIN, PASSWORD, "");
            for (var table : List.of("banner_daily_stats", "banner_group_banners", "banners", "banner_group_slots", "banner_groups")) {
                jdbcTemplate.update("DELETE FROM " + table);
            }
        }
    }

    private static byte[] wideImage() throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(984, 120, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    /** Its tools stayed alone over the title while the name and its ground went (a phone, 2026-12-29). */
    @Test
    void overAPostTheToolsAndTheNameStayOrGoTogether() {
        open(360);
        page.navigate(TALK + "/" + post);
        for (var part : List.of(".post-top [aria-label='목록']", ".post-top [aria-label='검색']", ".board-name-link")) {
            page.evaluate("part => { document.activeElement.blur(); document.querySelector(part).focus({ focusVisible: true, preventScroll: true }); }", part);
            pull(300);
            assertThat(page.locator("#phone-bar")).hasClass(Pattern.compile("is-away"));
            page.waitForTimeout(300); // Longer than it takes to go.
            assertThat(page.locator(".post-top").boundingBox().y).as("the tools, " + part + " in use").isCloseTo(0, within(1.0));
            assertThat(page.locator(".board-name-link").boundingBox().y).as("the name, " + part + " in use").isCloseTo(0, within(1.0));
        }
        page.evaluate("document.activeElement.blur()");
        expectTopAt(".board-name-link", -44);
        expectTopAt(".post-top", -44);
    }

    @Test
    void aWideScreenHasNoneOfIt() {
        open(1280);
        for (var address : List.of("/", TALK, TALK + "/" + post)) {
            page.navigate(address);
            for (var part : page.locator("#board-strip, .top-tools, .post-top").all()) {
                assertThat(part).isHidden();
            }
            assertThat(page.locator("#site-header")).isVisible();
        }
        page.navigate("/popular");
        assertThat(page.locator("#popular-title")).isVisible();
        assertThat(page.locator("#post-" + post + " .article-votes")).hasText("14");
        screenshot("popular-wide");
    }
}
