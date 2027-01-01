package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.link.LinkSummary;
import com.javaboard.domain.link.PostLink;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Route;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** "오늘의 링크" in headless Chromium: the boxes on a wide screen, the row of names and the search on a phone, and an opened link counted. */
@BrowserTest
class TodayLinksBrowserTest extends BrowserTestSupport {

    private static final String LONG = "아주 길게 이어지는 글 제목이라서 좁은 화면에서는 한 줄에 모두 들어가지 않는 글";

    /** Of the summaries' lines: the first and last link of the box differ by their borders. */
    private static final String SAME_HEIGHT = "() => new Set([...document.querySelectorAll('#today-links .today-link-summary')].map(line => line.offsetHeight)).size === 1";

    /** Neither a long address nor a title without a space stands out of its box. */
    private static final String INSIDE = "() => [...document.querySelectorAll('.today-link-title > a')].filter(link => link.offsetParent)"
            + ".every(link => link.getBoundingClientRect().right <= link.closest('li').getBoundingClientRect().right + 0.5)";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeAll
    void seed() {
        var writer = members().member("browser-links-writer", "Br0wser!links", "링크올린회원");
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("bln_group", "링크 그룹", 0, true);
            entityManager.persist(group);
            for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1").entrySet()) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(), AclSubjectType.LEVEL, rule.getValue()));
            }
            var board = new Board(group, "bln_talk", new BoardSettings("링크 게시판", null, 20, DeletedCommentDisplay.SHOW_TEXT, 0, true));
            entityManager.persist(board);
            for (int i = 0; i < 4; i++) {
                var post = Article.post(board, writer, LONG + " " + i, "본문", false);
                entityManager.persist(post);
                post.startThread();
                var key = "browser-links-" + i;
                var told = new LinkSummary(key);
                if (i == 1) { // Nobody could read it.
                    told.tried(Instant.now(), null, false, null, null, null);
                } else {
                    told.tried(Instant.now(), Instant.now(), false, "하드웨어데일리", (i == 0 ? "REGISTERED_ECC_".repeat(8) : "") + "서버용 메모리 값 내림 " + i, "석 달 만에 4% 내림. 봄까지 더 내릴 전망.");
                }
                entityManager.persist(told);
                entityManager.persist(new PostLink(post.getId(), board.getId(), key, "https://news.example.com/a-very-long-address-that-has-no-room-on-a-phone/and-goes-on/" + i, "news.example.com",
                        Instant.now().minus(Duration.ofSeconds(i))));
            }
        });
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, true);
    }

    @AfterAll
    void forget() {
        siteSettings().put(LinkSummarySettings.ENABLED_KEY, false);
        siteSettings().put(HomeLayout.ROWS, "");
        jdbcTemplate.update("DELETE FROM post_links WHERE host = 'news.example.com'");
    }

    private void open(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 760).setIsMobile(width < 1024).setHasTouch(width < 1024));
    }

    @Test
    void aWideScreenHasTheBoxOnTheHomePageAndBesideTheOthers() {
        siteSettings().put(HomeLayout.ROWS, "recent2\nbln_talk | links");
        open(1280);
        page.navigate("/");
        var half = page.locator("#today-links").boundingBox();
        assertThat(Math.abs(half.width - page.locator(".board-widget[data-board=bln_talk]").boundingBox().width)).as("a half box beside the board's").isLessThan(1.5);
        assertThat((Boolean) page.locator("#today-links").evaluate("box => box.scrollWidth <= box.clientWidth")).isTrue();
        assertThat(page.locator("#today-links .today-link-author:visible")).hasCount(0);
        assertThat((Boolean) page.evaluate(SAME_HEIGHT)).as("with a summary or without, in a half box").isTrue();
        assertThat((Boolean) page.evaluate(INSIDE)).as("in a half box").isTrue();
        screenshot("today-links-half");
        siteSettings().put(HomeLayout.ROWS, "recent2\nlinks");
        page.navigate("/");
        assertThat(page.locator("#today-links .today-link-author:visible")).hasCount(3);
        assertThat((Boolean) page.evaluate(SAME_HEIGHT)).as("and in a wide one").isTrue();
        assertThat(page.locator("#today-links li")).hasCount(3);
        assertThat(page.locator("#today-links-side")).hasCount(0);
        page.navigate("/boards/bln_talk");
        var box = page.locator("#today-links-side");
        assertThat(box.locator("li")).hasCount(3);
        assertThat(box.boundingBox().y).as("under the menu").isGreaterThan(page.locator("#board-menu").boundingBox().y);
        screenshot("today-links-side");
        assertThat((Boolean) page.evaluate(INSIDE)).as("in the narrow box").isTrue();
        var post = box.locator(".today-link-post > a").first();
        assertThat((Boolean) post.evaluate("link => link.offsetHeight < 22 && link.scrollWidth > link.clientWidth")).as("a long title is cut on its line").isTrue();
        box.getByText("더보기").click();
        page.waitForURL("**/links");
        assertThat(page.locator(".today-link-title")).hasCount(4);
        screenshot("today-links-1280");
        // The magnifier's box opens in the head row, which stays as tall as it was.
        var head = page.locator(".today-links-head");
        double before = head.boundingBox().height;
        page.locator(".search-open").click();
        assertThat(page.locator("#search-query")).isFocused();
        assertThat(Math.abs(head.boundingBox().height - before)).isLessThan(8);
    }

    @ParameterizedTest
    @ValueSource(ints = {320, 360, 820})
    void aPhoneOpensThemFromTheRowOfNames(int width) {
        open(width);
        page.navigate("/boards/bln_talk");
        assertThat(page.locator("#today-links-side:visible")).hasCount(0);
        page.locator("#board-strip").getByText("링크", new com.microsoft.playwright.Locator.GetByTextOptions().setExact(true)).click();
        page.waitForURL("**/links");
        assertThat(page.locator("#board-strip [aria-current]")).hasText("링크");
        var strip = page.locator("#board-strip").boundingBox();
        assertThat(page.locator(".today-link-source").first().boundingBox().y - strip.y - strip.height).as("only the check's line where the name was").isBetween(30.0, 54.0);
        assertThat(page.locator(".today-links .list-check")).isVisible();
        expectNoSidewaysScroll("links " + width);
        assertThat((Boolean) page.evaluate(INSIDE)).as("on a phone").isTrue();
        screenshot("today-links-" + width);
        page.locator(".top-search").click();
        page.locator("#search-query").fill("메모리 값 내림 2");
        page.keyboard().press("Enter");
        page.waitForURL("**/links?q=*");
        assertThat(page.locator(".today-link-title")).hasCount(1);
        expectNoSidewaysScroll("found " + width);
    }

    /** The link opens its own address in a new tab; the page tells the server beside it, once. */
    @Test
    void anOpenedLinkIsTold() {
        open(1280);
        context.route("https://news.example.com/**", route -> route.fulfill(new Route.FulfillOptions().setBody("기사")));
        page.navigate("/links");
        var link = page.locator(".today-link-title > a").first();
        page.waitForResponse(answer -> answer.url().contains("/go/link?i=") && answer.status() == 204, () -> {
            var tab = context.waitForPage(link::click);
            assertThat(tab.url()).startsWith("https://news.example.com/");
        });
        page.onRequest(request -> assertThat(request.url()).as("not twice").doesNotContain("/go/link"));
        context.waitForPage(link::click);
        page.waitForTimeout(300);
    }
}
