package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.BoundingBox;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The home page layout in headless Chromium: two columns with the sidebar on the right on a desktop,
 * where visitors get only the logo in the header (a phone's page is in
 * SidebarMenuBrowserTest), and one gap between all the boxes. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class HomeScreensBrowserTest extends BrowserTestSupport {

    private static final String TITLE = "첫 화면 글자 비교";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @BeforeAll
    void seed() {
        // First in the menu so the home page widgets (first boards only) include these boards.
        var writer = members().member("browser-home-writer", null, "첫화면글쓴이");
        var group = groupRepository.save(new BoardGroup("hgap_group", "간격 그룹", -100, true));
        for (var code : new String[]{"hgap_left", "hgap_right"}) {
            var board = boardRepository.save(new Board(group, code, new BoardSettings("간격 " + code.substring(5), null, 15,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, new BoardVoting(false, false, false), false)));
            transactionTemplate.executeWithoutResult(status -> {
                var article = Article.post(board, writer, TITLE + " " + code, "본문입니다.", false);
                entityManager.persist(article);
                article.startThread();
                events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), article.getId()));
            });
        }
        aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), AclPermission.LIST,
                AclSubjectType.LEVEL, "1"));
    }

    @Test
    void theBoxesOfTheHomePageAreAllTheSameGapApart() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        var header = box("#site-header");
        var recent = box("#recent-posts");
        var widgets = page.locator(".board-group", new Page.LocatorOptions().setHasText("간격 left")).locator(".board-widget");
        var left = widgets.nth(0).boundingBox();
        var right = widgets.nth(1).boundingBox();
        var gap = right.x - left.x - left.width;
        assertThat(gap).as("between two boards").isBetween(12.0, 17.0);
        assertThat(recent.y - header.y - header.height).as("under the header").isCloseTo(gap, within(1.0));
        assertThat(box("#site-sidebar").x - recent.x - recent.width).as("beside the sidebar").isCloseTo(gap, within(1.0));
        assertThat(page.locator(".board-group").first().boundingBox().y - recent.y - recent.height)
                .as("under the newest posts").isCloseTo(gap, within(1.0));
    }

    /** A page that has just opened does not know yet that the mouse is on it: a bar paler until then blinks at every move. */
    @Test
    void theWindowsScrollBarStaysTheSameFromPageToPage() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        page.mouse().move(640, 400);
        var window = page.locator("html");
        var underTheMouse = style(window, "scrollbarColor");
        page.navigate("/recent");
        assertThat(style(window, "scrollbarColor")).isEqualTo(underTheMouse);
    }

    @Test
    void theNewestPostsLookLikeTheBoardsUnderThem() {
        for (int width : new int[]{1280, 390}) {
            openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
            page.navigate("/");
            assertThat(titleLook("#recent-posts")).as("titles at " + width).isEqualTo(titleLook(".board-widget"));
            for (var box : new String[]{"#recent-posts", ".board-widget"}) {
                assertThat(page.locator(box + " a[aria-label$='더보기']").first()).hasCSS("font-size", "12px");
            }
            if (width == 1280) {
                assertThat(row("#recent-posts").boundingBox().height).as("a row's height")
                        .isCloseTo(row(".board-widget").boundingBox().height, within(1.0));
                // User decision 2026-12-26: the board's name is one more mark after the title, as small and as high as the "N".
                var fresh = page.locator("#recent-posts li", new Page.LocatorOptions().setHas(page.locator(".fresh-mark"))).first();
                var name = fresh.locator(".board-mark");
                var mark = fresh.locator(".fresh-mark");
                assertThat(name).hasCSS("font-size", (String) mark.evaluate("mark => getComputedStyle(mark).fontSize"));
                assertThat(name.boundingBox().y + name.boundingBox().height / 2).as("as high as the N")
                        .isCloseTo(mark.boundingBox().y + mark.boundingBox().height / 2, within(1.0));
            }
        }
    }

    /** User decision 2026-12-27: small and faint, the tops of the letters level with the title's; on a phone a line under it. */
    @Test
    void theAuthorsAndDatesAreSmallFaintAndHigh() {
        for (int width : new int[]{1280, 390}) {
            openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
            page.navigate("/");
            var recent = row("#recent-posts");
            var author = recent.locator(".row-author");
            var date = row(".board-widget").locator(".row-date");
            assertThat(author).hasCSS("font-size", "12px");
            assertThat(date).hasCSS("font-size", "12px");
            assertThat(style(author, "color")).as("as faint as the date").isEqualTo(style(date, "color"));
            assertThat(middle(date)).as("over the middle of the line").isLessThan(middle(row(".board-widget")) - 1);
            if (width == 1280) {
                assertThat(recent.locator(".row-date")).hasCSS("font-size", "12px");
                assertThat(middle(recent.locator(".row-date"))).isLessThan(middle(recent) - 1);
                assertThat(middle(author)).as("as high as the date").isCloseTo(middle(recent.locator(".row-date")), within(1.0));
            } else {
                assertThat(middle(author)).as("under the title").isGreaterThan(middle(recent.locator(".post-title")) + 10);
            }
            expectNoSidewaysScroll("home-dates-" + width);
        }
    }

    /**
     * User decisions 2026-12-27 and 28: in a half box the titles need the room, so {@code recent} leaves the authors out and {@code recent2},
     * for a wide box, shows them. On a phone neither does.
     */
    @Test
    void theNewestPostsOfAHalfBoxLeaveTheAuthorsOut() {
        siteSettings().set(HomeLayout.ROWS, "recent2 30\nrecent 30 | hgap_left");
        try {
            openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
            page.navigate("/");
            var wide = row("[data-list=recent2]");
            var half = row("[data-list=recent]");
            assertThat(wide.locator(".row-author")).isVisible();
            assertThat(half.locator(".row-author")).isHidden();
            for (var row : new Locator[]{wide, half}) {
                var name = row.locator(".board-mark").boundingBox();
                var marks = row.locator(".title-line").boundingBox();
                assertThat(name.x - marks.x - marks.width).as("the board's name right after the title").isBetween(0.0, 12.0);
                var date = row.locator(".row-date").boundingBox();
                var line = row.boundingBox();
                assertThat(line.x + line.width - date.x - date.width).as("the date at the end of the line").isBetween(0.0, 12.0);
            }
            screenshot("home-recent-forms-desktop");
            var left = (Number) half.evaluate("""
                    row => {
                        row.querySelector(".post-title").textContent = "아주 긴 제목 ".repeat(30);
                        return row.querySelector(".row-date").getBoundingClientRect().left - row.querySelector(".board-mark").getBoundingClientRect().right;
                    }""");
            assertThat(left.doubleValue()).as("a long title goes on to the date").isBetween(0.0, 16.0);

            openPage(new Browser.NewContextOptions().setViewportSize(390, 800));
            page.navigate("/");
            for (var list : new String[]{"recent2", "recent"}) { // The board and the day under the title in both.
                assertThat(row("[data-list=" + list + "]").locator(".row-board")).isVisible();
                assertThat(row("[data-list=" + list + "]").locator(".row-name")).isHidden();
            }
            expectNoSidewaysScroll("home-recent-forms-mobile");
        } finally {
            siteSettings().set(HomeLayout.ROWS, "");
        }
    }

    private static double middle(Locator part) {
        return part.boundingBox().y + part.boundingBox().height / 2;
    }

    @Test
    void aWideBoxTakesBothColumnsAndHalvesShareTheRow() {
        siteSettings().set(HomeLayout.ROWS, "recent 5\nhgap_left | hgap_right\nhgap_right 3");
        try {
            openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
            page.navigate("/");
            var recent = box("#recent-posts");
            var widgets = page.locator("#home-columns .board-widget");
            var left = widgets.nth(0).boundingBox();
            var right = widgets.nth(1).boundingBox();
            var wide = widgets.nth(2).boundingBox();
            var gap = right.x - left.x - left.width;
            assertThat(right.y).as("halves share a row").isCloseTo(left.y, within(1.0));
            assertThat(wide.width).as("as wide as both").isCloseTo(recent.width, within(1.0));
            assertThat(right.x + right.width).isCloseTo(wide.x + wide.width, within(1.0));
            assertThat(left.y - recent.y - recent.height).as("one gap everywhere").isCloseTo(gap, within(1.0));
            assertThat(wide.y - Math.max(left.y + left.height, right.y + right.height)).isCloseTo(gap, within(1.0));
            screenshot("home-rows-desktop");

            openPage(new Browser.NewContextOptions().setViewportSize(390, 800));
            page.navigate("/");
            assertThat(widthOf(0)).as("one column on a phone").isCloseTo(widthOf(2), within(1.0));
            expectNoSidewaysScroll("home-rows-mobile");
        } finally {
            siteSettings().set(HomeLayout.ROWS, "");
        }
    }

    /** User decision 2026-12-28: a phone's home page is one list of the newest posts, whatever boxes a wide screen has. */
    @Test
    void aPhonesHomePageIsOneListOfTheNewestPosts() {
        siteSettings().set(HomeLayout.ROWS, "hgap_left | hgap_right\nrecent 5");
        try {
            openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                    .setUserAgent("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"));
            page.navigate("/");
            assertThat(page.locator("#content .board-widget, #home-columns")).hasCount(0);
            var row = row("#phone-posts");
            assertThat(row.locator(".row-board")).hasText("간격 left");
            assertThat(row.locator(".row-when")).isVisible();
            assertThat(row.locator(".row-name")).isHidden();
            assertThat(middle(row.locator(".row-author"))).as("under the title").isGreaterThan(middle(row.locator(".post-title")) + 10);
            expectNoSidewaysScroll("home-one-list");
            screenshot("home-one-list");

            // A page without the newest posts shows what the administrator placed.
            siteSettings().set(HomeLayout.ROWS, "hgap_left | hgap_right");
            page.navigate("/");
            assertThat(page.locator("#phone-posts")).hasCount(0);
            assertThat(page.locator("#home-columns .board-widget")).hasCount(2);
            expectNoSidewaysScroll("home-boxes-on-a-phone");
        } finally {
            siteSettings().set(HomeLayout.ROWS, "");
        }
    }

    private double widthOf(int widget) {
        return page.locator("#home-columns .board-widget").nth(widget).boundingBox().width;
    }

    private Locator row(String box) {
        return page.locator(box + " li a", new Page.LocatorOptions().setHasText(TITLE + " hgap_left"));
    }

    /** The size, line height, weight and color of a post's title in a box of the home page. */
    private Object titleLook(String box) {
        return row(box).locator(".post-title").evaluate("""
                title => { const s = getComputedStyle(title); return [s.fontSize, s.lineHeight, s.fontWeight, s.color].join(' '); }""");
    }

    private BoundingBox box(String selector) {
        return page.locator(selector).boundingBox();
    }

    @Test
    void onADesktopTheSidebarSitsRightOfTheContentAndTheHeaderHasOnlyTheLogo() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        screenshot("home-desktop");

        var content = page.locator("#content").boundingBox();
        var sidebar = page.locator("#site-sidebar").boundingBox();
        assertThat(sidebar.x).as("sidebar right of the content").isGreaterThan(content.x + content.width - 1);
        assertThat(sidebar.width / (content.width + sidebar.width)).as("sidebar share").isBetween(0.2, 0.27);
        assertThat(page.locator("#menu-toggle")).hasCount(0);
        assertThat(page.locator("#site-header a:visible")).hasCount(1);
        assertThat(page.locator("#site-header a[href='/']")).containsText("javaboard", new com.microsoft.playwright.assertions.LocatorAssertions.ContainsTextOptions().setIgnoreCase(true));
        // On a wide screen visitors sign in and sign up from the sidebar login card, not from the bar of a phone.
        assertThat(page.locator("#phone-bar")).isHidden();
        assertThat(page.locator("#login-card a[href='/register']")).isVisible();
        assertThat(page.locator("#site-footer")).isVisible();
    }
}
