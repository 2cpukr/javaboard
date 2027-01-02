package com.javaboard.browser;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Page;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.awt.Color;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * 내 글 모음 in headless Chromium: a member puts posts in, dresses the collection (a picked style and theme are sent at
 * once, pasted theme colours, a logo, a footer in the web editor), and a visitor looks at it on a desktop and a phone.
 * Nothing is refused by the page's security policy and nothing scrolls sideways. Screenshots go to
 * build/browser-screenshots.
 */
@BrowserTest
class PostCollectionBrowserTest extends CollectionBrowserTestSupport {

    private static final String MEMBER = "browser-collection";
    private static final String PASSWORD = "Br0wser!collection";
    private static final String LOOK = "/my/collection/look";
    private static final Map<String, String> LISTS = Map.of("TILES", ".pc-tiles", "MAGAZINE", ".pc-magazine", "LIST", ".pc-list");

    @Autowired
    private StorageTimeZone storageTimeZone;

    @BeforeAll
    void seed() {
        members().member(MEMBER, PASSWORD, "서버하는곰");
        boards("brpc", "모음 그룹");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    /** Writes a post and puts it in the collection from its page. */
    private void put(String board, String title, Path picture) {
        write(board, title, picture);
        page.locator("button.collection-button").click();
        assertThat(page.locator(".collection-added")).containsText("모음에 넣었습니다.");
    }

    @Test
    void aMemberDressesTheirCollectionAndAVisitorLooksAtIt() throws Exception {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900));
        signInAs(MEMBER, PASSWORD);
        page.navigate("/my/collection");
        screenshot("collection-manage-empty");
        put("brpc_open", "조용한 미니 서버 만들기", picture(800, 600, new Color(0xc9d6d2), new Color(0x30363a)));
        put("brpc_open", "백업은 왜 세 벌이어야 할까", null);
        put("brpc_members", "배선 정리 전과 후", picture(600, 800, new Color(0x343a46), new Color(0xe2773a)));
        screenshot("collection-added");
        put("brpc_open", "집에서 쓰는 24U 랙 구축기", picture(800, 600, new Color(0xd9d2c5), new Color(0x23282f)));
        page.locator("#comments textarea").first().fill("잘 보았습니다.");
        page.locator("#comment-form button[type=submit]").click();
        assertThat(page.locator(".comment-content")).containsText("잘 보았습니다.");

        page.navigate("/my/collection");
        page.locator("#collection-open").click();
        var address = page.locator("[data-copy]").getAttribute("data-copy");
        screenshot("collection-manage");
        page.locator("#collection-tabs a[href$='/look']").click();
        page.waitForLoadState();
        page.locator("#logo input[type=file]").setInputFiles(picture(200, 200, new Color(0xf3bd5b), new Color(0x8c5733)));
        assertThat(page.locator("img.pc-has-logo")).isVisible();
        assertThat(page.locator("#desk-logo img")).isVisible();
        page.locator("#banner input[type=file]").setInputFiles(picture(1200, 300, new Color(0x1f3b45), new Color(0xf3d9a0)));
        assertThat(page.locator("img.pc-has-banner")).isVisible();
        openFooter().click();
        page.keyboard().type("서버하는곰 · 집에서 서버를 굴리는 사람");
        assertThat(page.locator("#footer .char-count-value")).hasText("22");
        page.locator("#footer .rich-editor input[type=file]").setInputFiles(picture(80, 40, new Color(0xc9d6d2), new Color(0x30363a)));
        assertThat(page.locator("#footer .rich-input img.rich-image")).hasJSProperty("naturalWidth", 80);
        page.locator("#footer button.pc-button-main").click();
        page.waitForURL(url -> url.endsWith("/look#footer"));
        assertThat(page.locator(".pc-footer-now")).containsText("집에서 서버를 굴리는 사람");
        assertThat(openFooter()).containsText("집에서 서버를 굴리는 사람");
        assertThat(page.locator("#footer .rich-input img.rich-image")).hasJSProperty("naturalWidth", 80);
        assertThat(page.locator("#footer .char-count-value")).hasText("28");
        screenshot("collection-look");

        changesTheAddress();
        // The address from before leads to the one chosen.
        page.navigate(address);
        page.waitForURL(url -> url.endsWith("/moum/bear-server"));
        assertThat(page.locator(".pc-tiles > li")).hasCount(4);
        page.context().grantPermissions(List.of("clipboard-read", "clipboard-write"));
        page.locator(".pc-head button[aria-label='URL']").click();
        assertThat(page.locator(".site-toast")).containsText("복사했습니다.");
        screenshot("collection-owner");
        for (var style : new String[]{"MAGAZINE", "LIST", "TILES"}) {
            page.navigate(LOOK);
            pick("style", style);
            assertThat(page.locator("#preview " + LISTS.get(style))).isVisible();
            visit(address, style, 1280);
            visit(address, style, 390);
        }
        takesInATheme();
        page.navigate(address);
        assertThat(page.locator("html")).hasAttribute("data-theme", "nord");
        screenshot("collection-nord");
        looksAtTheVisits();
    }

    /** The box of the address stays folded until it is asked for; the last change is asked about first. */
    private void changesTheAddress() {
        page.navigate("/my/collection");
        assertThat(page.locator("#address")).isHidden();
        page.locator("#address-open").click();
        assertThat(page.locator("#address-input")).isFocused();
        page.locator("#address-input").fill("left-behind");
        page.locator("#address-close").click();
        assertThat(page.locator("#address")).isHidden();
        assertThat(page.locator("#address-open")).isFocused();
        page.locator("#address-open").click();
        assertThat(page.locator("#address-input")).not().hasValue("left-behind");
        page.locator("#address-input").fill("bear-server");
        page.locator("#address button.pc-button-main").click();
        assertThat(page.locator("#collection-address")).containsText("bear-server");
        page.locator("#address-open").click();
        assertThat(page.locator("#address-rule")).containsText("앞으로 한 번만 더");
        page.locator("#address-input").fill("rack-story");
        page.locator("#address button.pc-button-main").click();
        assertThat(page.locator("#address-last")).isVisible();
        assertThat(page.locator("#address-last")).containsText("이번이 마지막입니다.");
        page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("build/browser-screenshots/collection-address-last.png")));
        page.locator("#address-last button").first().click();
        assertThat(page.locator("#address-last")).isHidden();
        assertThat(page.locator("#collection-address")).containsText("bear-server");
    }

    private void takesInATheme() {
        page.navigate(LOOK);
        page.locator("#theme-more > summary").click();
        page.locator("#theme-import summary").click();
        page.locator("textarea[name=code]").fill("테마가 아닌 글");
        page.locator("#theme-import details button").click();
        assertThat(page.locator("#theme-code-error")).containsText("테마 색을 찾지 못했습니다");
        assertThat(page.locator("textarea[name=code][aria-invalid=true]")).isFocused();
        page.locator("textarea[name=code]").fill("""
                :root { --background: #fff3c4; --card: #fffbe8; --foreground: #efcb55; --primary: #ffe27a; --primary-foreground: #ffffff; --border: #f5e29a; }
                .dark { --background: #15181f; --card: #1e232d; --foreground: #e5e8ee; --primary: #8ab4ff; --primary-foreground: #10151f; --border: #323947; }""");
        page.locator("#theme-import details button").click();
        assertThat(page.locator("#theme-choices")).containsText("글자색만 진하게 고쳤습니다");
        page.locator("#theme").screenshot(new Locator.ScreenshotOptions().setPath(Path.of("build/browser-screenshots/collection-theme.png")));
        page.locator("input[name=colors]").last().check();
        assertThat(page.locator("#theme-preview")).hasAttribute("href",
                Pattern.compile("palette=15181f-1e232d-e5e8ee-8ab4ff-10151f-323947$"));
        page.locator("#theme-choices button").click();
        assertThat(page.locator("#theme input[name=theme]:checked")).hasValue("imported");
        assertThat(page.locator("#preview [data-palette]")).hasCSS("background-color", "rgb(21, 24, 31)");
        pick("theme", "nord");
        assertThat(page.locator("#theme input[name=theme]:checked")).hasValue("nord");
        assertThat(page.locator("#preview [data-theme=nord]")).isVisible();
    }

    /** A picked style changes only its part of the page: the footer being written meanwhile stays in its editor. */
    @Test
    void theFooterBeingWrittenOutlivesAPickedStyle() throws Exception {
        members().member("browser-footer", PASSWORD, "꼬리말쓰는곰");
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900));
        signInAs("browser-footer", PASSWORD);
        put("brpc_open", "꼬리말 시험 글", null);
        page.navigate(LOOK);
        var footer = openFooter();
        footer.click();
        page.keyboard().type("아직 저장 안 한 꼬리말");
        page.locator("#footer .rich-editor input[type=file]").setInputFiles(picture(80, 40, new Color(0xc9d6d2), new Color(0x30363a)));
        assertThat(footer.locator("img.rich-image")).hasJSProperty("naturalWidth", 80);
        pick("style", "LIST");
        assertThat(page.locator("#preview .pc-list")).isVisible();
        assertThat(page.locator(".site-toast")).containsText("스타일을 바꿨습니다.");
        assertThat(footer).containsText("아직 저장 안 한 꼬리말");
        assertThat(footer.locator("img.rich-image")).hasJSProperty("naturalWidth", 80);
        // By the keyboard the choice keeps the focus, so the arrow keys go on from it.
        page.locator("input[name=style]:checked").focus();
        page.keyboard().press("ArrowLeft");
        assertThat(page.locator("#preview .pc-magazine")).isVisible();
        assertThat(page.locator("input[name=style][value=MAGAZINE]")).isFocused();
        assertThat(footer).containsText("아직 저장 안 한 꼬리말");
        page.locator("#footer button.pc-button-main").click();
        page.waitForURL(url -> url.endsWith("#footer"));
        assertThat(page.locator(".pc-footer-now")).containsText("아직 저장 안 한 꼬리말");
        Assertions.assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_collections WHERE footer_text LIKE '%아직 저장 안 한 꼬리말%'", Long.class)).isOne();
    }

    /** 글 넣기 puts posts in where they stand; 넣은 글 puts them in order by dragging, the arrow keys and "맨 위로". */
    @Test
    void postsArePutInAndDraggedIntoOrder() throws Exception {
        members().member("browser-order", PASSWORD, "순서정하는곰");
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900));
        signInAs("browser-order", PASSWORD);
        for (var title : new String[]{"순서 하나", "순서 둘", "순서 셋"}) {
            write("brpc_open", title, null);
        }
        page.navigate("/my/collection/add");
        for (var title : new String[]{"순서 하나", "순서 둘", "순서 셋"}) {
            page.locator("button[aria-label='" + title + " 모음에 넣기']").click();
            assertThat(page.locator("#found-posts li", new Page.LocatorOptions().setHasText(title))).containsText("넣음");
        }
        assertThat(page.locator("#collection-tabs [href='/my/collection'] span")).hasText("3");
        screenshot("collection-add");
        page.locator("#collection-tabs [href='/my/collection']").click();
        page.waitForLoadState();
        expectOrder("순서 셋", "순서 둘", "순서 하나");

        dragTo("순서 하나", "순서 셋");
        expectOrder("순서 하나", "순서 셋", "순서 둘");
        page.locator("[aria-label='순서 하나 순서 바꾸기']").focus();
        page.keyboard().press("ArrowDown");
        page.keyboard().press("ArrowDown");
        assertThat(page.locator("[aria-label='순서 하나 순서 바꾸기']")).isFocused();
        expectOrder("순서 셋", "순서 둘", "순서 하나");
        page.locator("[aria-label='순서 둘 맨 위로']").click();
        expectOrder("순서 둘", "순서 셋", "순서 하나");
        page.locator("[aria-label='순서 셋 모음에서 빼기']").click();
        expectOrder("순서 둘", "순서 하나");
        assertThat(page.locator("#collection-tabs [href='/my/collection'] span")).hasText("2");

        page.setViewportSize(390, 844);
        dragTo("순서 하나", "순서 둘");
        expectOrder("순서 하나", "순서 둘");
        for (var path : new String[]{"/my/collection?address=edit", "/my/collection/add", LOOK}) {
            page.navigate(path);
            expectNoSidewaysScroll(path);
        }
    }

    /** As shown now and, once saved, as the page has it when loaded again. */
    private void expectOrder(String... titles) {
        assertThat(page.locator("#posts .pc-title")).hasText(titles);
        page.waitForCondition(() -> jdbcTemplate.queryForList("SELECT a.title FROM post_collection_items i JOIN articles a ON a.id = i.article_id "
                + "JOIN post_collections c ON c.id = i.collection_id JOIN users u ON u.id = c.member_id WHERE u.username = 'browser-order' "
                + "ORDER BY i.sort_order", String.class).equals(List.of(titles)));
        page.reload();
        assertThat(page.locator("#posts .pc-title")).hasText(titles);
    }

    private void dragTo(String title, String above) {
        var grip = page.locator("[aria-label='" + title + " 순서 바꾸기']").boundingBox();
        var row = page.locator("#posts li", new Page.LocatorOptions().setHasText(above)).boundingBox();
        page.mouse().move(grip.x + grip.width / 2, grip.y + grip.height / 2);
        page.mouse().down();
        page.mouse().move(grip.x + grip.width / 2, row.y + 8, new Mouse.MoveOptions().setSteps(8));
        page.mouse().up();
    }

    /** The statistics over 30 days, on a desktop and a phone; the bars stand where their numbers say. */
    private void looksAtTheVisits() {
        var collection = jdbcTemplate.queryForObject("SELECT c.id FROM post_collections c JOIN users u ON u.id = c.member_id "
                + "WHERE u.username = ?", Long.class, MEMBER);
        jdbcTemplate.update("DELETE FROM post_collection_visit_stats WHERE collection_id = ?", collection);
        var today = LocalDate.now(storageTimeZone.zone());
        for (int day = 0; day < 30; day++) {
            visits(collection, today.minusDays(day), "PEOPLE", "", 0L, day == 11 ? 61 : 8 + day * 7 % 23);
        }
        for (var source : new String[]{"", "google.com", "search.naver.com", "@here", "clien.net", "a.example", "b.example"}) {
            visits(collection, today, "SOURCE", source, 0L, 100 - source.length());
        }
        for (var bot : new String[]{"GOOGLE", "NAVER", "OTHER"}) {
            visits(collection, today.minusDays(bot.length()), "BOT", bot, 0L, 10L * bot.length());
        }
        for (var post : jdbcTemplate.queryForList("SELECT article_id FROM post_collection_items WHERE collection_id = ?", Long.class, collection)) {
            visits(collection, today, "POST", "", post, 100 + post);
            visits(collection, today, "POST_BOT", "GOOGLE", post, 9);
            visits(collection, today, "POST_BOT", "NAVER", post, 5);
        }
        page.navigate("/my/collection");
        page.locator("a[href='/my/collection/visits']").click();
        assertThat(page.locator(".pc-bars rect")).hasCount(30);
        assertThat(page.locator(".pc-bars text")).hasText(new String[]{"61", "8"});
        var chart = page.locator(".pc-bars").boundingBox();
        var highest = page.locator(".pc-bars rect").nth(18).boundingBox();
        Assertions.assertThat(chart.y + chart.height - highest.y).isCloseTo(chart.height * 0.86, Assertions.within(2.0));
        screenshot("collection-visits-1280");
        page.setViewportSize(390, 844);
        expectNoSidewaysScroll("visits 390");
        screenshot("collection-visits-390");
        for (var range : new String[]{"7일", "1년"}) {
            page.locator(".pc-ranges a", new Page.LocatorOptions().setHasText(range)).click();
            assertThat(page.locator(".pc-ranges a[aria-current]")).hasText(range);
            page.locator("#days").screenshot(new Locator.ScreenshotOptions().setPath(
                    Path.of("build/browser-screenshots/collection-visits-" + (range.equals("7일") ? "week" : "year") + ".png")));
        }
    }

    private void visits(Long collection, LocalDate day, String kind, String name, Long post, long visits) {
        jdbcTemplate.update("INSERT INTO post_collection_visit_stats (collection_id, stat_date, kind, name, article_id, visits) "
                + "VALUES (?, ?, ?, ?, ?, ?)", collection, day, kind, name, post, visits);
    }

    /** The collection and one of its posts as a visitor sees them. */
    private void visit(String address, String style, int width) {
        try (var visitor = browser.newContext(new Browser.NewContextOptions().setViewportSize(width, 844).setLocale("ko-KR"))) {
            var member = page;
            page = visitor.newPage();
            try {
                page.navigate(address);
                assertThat(page.locator(".pc a[href^='/login?next=/moum/']").first()).isVisible(); // the one for members
                screenshot("collection-" + style.toLowerCase(Locale.ROOT) + "-" + width);
                expectNoSidewaysScroll(style + " " + width);
                expectOneTextSize(style + " " + width);
                page.locator("a[href*='/moum/']", new Page.LocatorOptions().setHasText("24U")).first().click();
                assertThat(page.locator("#collection-footer")).containsText("집에서 서버를 굴리는 사람");
                assertThat(page.locator("#collection-footer img")).hasJSProperty("naturalWidth", 80);
                assertThat(page.locator("#comments")).containsText("로그인하면 댓글 1개를 볼 수 있습니다");
                screenshot("collection-post-" + width);
                expectNoSidewaysScroll("post " + width);
            } finally {
                page = member;
            }
        }
    }
}
