package com.javaboard.browser;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * 내 글 모음 in headless Chromium: a member puts posts in, dresses the collection (a picked style and theme are sent at
 * once, pasted theme colours, a logo, a footer in the web editor), and a visitor looks at it on a desktop and a phone.
 * Nothing is refused by the page's security policy and nothing scrolls sideways. Screenshots go to
 * build/browser-screenshots.
 */
@BrowserTest
class PostCollectionBrowserTest extends BrowserTestSupport {

    private static final String MEMBER = "browser-collection";
    private static final String PASSWORD = "Br0wser!collection";
    private static final String BODY = "창고에 두었던 24U 랙을 거실 옆 작은 방으로 옮겼습니다. 소음과 열이 걱정이라 팬 속도와 배선부터 다시 잡았고, 그 과정을 사진과 함께 남깁니다.";

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @BeforeAll
    void seed() {
        members().member(MEMBER, PASSWORD, "서버하는곰");
        var group = groupRepository.save(new BoardGroup("brc_group", "모음 그룹", -100, true));
        for (var code : new String[]{"brc_open", "brc_members"}) {
            var open = code.endsWith("open");
            var board = boardRepository.save(new Board(group, code, new BoardSettings(open ? "구축기" : "회원 갤러리", null, 15,
                    DeletedCommentDisplay.SHOW_TEXT, 0, true, BoardVoting.OFF, false, false,
                    new BoardAttachments(true, 2, 1000, "", true, ImagePosition.TOP, 800, false), BoardEditor.TEXT,
                    NewMark.DEFAULT, "basic", "basic")));
            for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
                allow(board, permission, open ? "1" : "2");
            }
            for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.COMMENT}) {
                allow(board, permission, "2");
            }
        }
        jdbcTemplate.update("UPDATE boards SET use_collection = true WHERE code LIKE 'brc\\_%' ESCAPE '\\'");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    private void allow(Board board, AclPermission permission, String level) {
        aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission, AclSubjectType.LEVEL, level));
    }

    private static Path picture(int width, int height, Color back, Color front) throws Exception {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(back);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(front);
        graphics.fillOval(width / 4, height / 4, width / 2, height / 2);
        graphics.dispose();
        var file = Files.createTempFile("collection-picture", ".png");
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    /** Writes a post and puts it in the collection from its page. */
    private void put(String board, String title, Path picture) {
        page.navigate("/boards/" + board + "/write");
        page.locator("#article-title-input, input[name=title]").first().fill(title);
        page.locator("textarea[name=content]").fill(BODY);
        if (picture != null) {
            page.locator("#content input[type=file]").first().setInputFiles(picture);
        }
        page.locator("#content form[enctype] button[type=submit]").last().click();
        assertThat(page.locator("#article-title")).containsText(title);
        page.locator("button.collection-button").click();
        assertThat(page.locator(".collection-added")).containsText("모음에 넣었습니다.");
    }

    private String shown(String box) {
        return page.locator(box).textContent().strip();
    }

    @Test
    void aMemberDressesTheirCollectionAndAVisitorLooksAtIt() throws Exception {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900));
        page.navigate("/login");
        page.locator("#username").fill(MEMBER);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
        page.navigate("/my/collection");
        screenshot("collection-manage-empty");
        put("brc_open", "조용한 미니 서버 만들기", picture(800, 600, new Color(0xc9d6d2), new Color(0x30363a)));
        put("brc_open", "백업은 왜 세 벌이어야 할까", null);
        put("brc_members", "배선 정리 전과 후", picture(600, 800, new Color(0x343a46), new Color(0xe2773a)));
        screenshot("collection-added");
        put("brc_open", "집에서 쓰는 24U 랙 구축기", picture(800, 600, new Color(0xd9d2c5), new Color(0x23282f)));
        page.locator("#comments textarea").first().fill("잘 보았습니다.");
        page.locator("#comment-form button[type=submit]").click();
        assertThat(page.locator(".comment-content")).containsText("잘 보았습니다.");

        page.navigate("/my/collection");
        page.locator("#collection-open").click();
        var address = shown("#collection-address");
        page.locator("#pictures input[type=file]").first().setInputFiles(picture(200, 200, new Color(0xf3bd5b), new Color(0x8c5733)));
        assertThat(page.locator("img.pc-has-logo")).isVisible();
        page.locator("#pictures input[type=file]").last().setInputFiles(picture(1200, 300, new Color(0x1f3b45), new Color(0xf3d9a0)));
        assertThat(page.locator("img.pc-has-banner")).isVisible();
        page.locator("#footer .rich-input").click();
        page.keyboard().type("서버하는곰 · 집에서 서버를 굴리는 사람");
        page.locator("#footer button.pc-button-main").click();
        page.waitForURL(url -> url.endsWith("#footer"));
        assertThat(page.locator("#footer .rich-input")).containsText("집에서 서버를 굴리는 사람");
        assertThat(page.locator("#footer .char-count-value")).hasText("22");
        screenshot("collection-manage");

        page.locator("#address-input").fill("bear-server");
        page.locator("#address button.pc-button-main").click();
        assertThat(page.locator("#address-rule")).containsText("앞으로 한 번만 더");
        page.locator("#address-input").fill("rack-story");
        page.locator("#address button.pc-button-main").click();
        assertThat(page.locator("#address-last")).isVisible();
        assertThat(page.locator("#address-last")).containsText("이번이 마지막입니다.");
        page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("build/browser-screenshots/collection-address-last.png")));
        page.locator("#address-last button").first().click();
        assertThat(page.locator("#address-last")).isHidden();
        assertThat(page.locator("#collection-address")).containsText("bear-server");

        // The address from before leads to the one chosen.
        page.navigate(address);
        page.waitForURL(url -> url.endsWith("/collections/bear-server"));
        assertThat(page.locator(".pc-tiles > li")).hasCount(4);
        screenshot("collection-owner");
        for (var style : new String[]{"MAGAZINE", "LIST", "TILES"}) {
            page.navigate("/my/collection");
            page.locator("input[name=style][value=" + style + "]").check();
            assertThat(page.locator(".collection-saved")).hasCount(1);
            visit(address, style, 1280);
            visit(address, style, 390);
        }

        page.navigate("/my/collection");
        page.locator("#theme-import summary").click();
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
        page.locator("input[name=theme][value=nord]").check();
        assertThat(page.locator("#theme input[name=theme]:checked")).hasValue("nord");
        page.navigate(address);
        assertThat(page.locator("html")).hasAttribute("data-theme", "nord");
        screenshot("collection-nord");
        looksAtTheVisits();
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
                assertThat(page.locator(".pc-more")).containsText("회원만 볼 수 있는 글이 1개 더 있습니다.");
                screenshot("collection-" + style.toLowerCase(Locale.ROOT) + "-" + width);
                expectNoSidewaysScroll(style + " " + width);
                page.locator("a[href*='/collections/']", new Page.LocatorOptions().setHasText("24U")).first().click();
                assertThat(page.locator("#collection-footer")).containsText("집에서 서버를 굴리는 사람");
                assertThat(page.locator("#comments")).containsText("로그인하면 댓글 1개를 볼 수 있습니다");
                screenshot("collection-post-" + width);
                expectNoSidewaysScroll("post " + width);
            } finally {
                page = member;
            }
        }
    }
}
