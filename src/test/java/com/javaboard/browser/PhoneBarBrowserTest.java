package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The bar at the bottom of a phone in headless Chromium (fragments/phone-bar, site-ui/phone-bar.js, user decision
 * 2026-12-28): it goes while the reader reads on and comes back as soon as they pull the page up a little, not when the
 * page moves by itself, 게시판 opens the menu and leads back to where they were, and it is out of the way where something
 * is written. Usernames start with "browser-bar-".
 */
@BrowserTest
class PhoneBarBrowserTest extends BrowserTestSupport {

    private static final String WRITER = "browser-bar-writer";
    private static final String PASSWORD = "Br0wser!bar";
    private static final String PHONE = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    private String post;

    @BeforeAll
    void seed() {
        var writer = members().member(WRITER, PASSWORD, "막대보는이");
        post = transactionTemplate.execute(status -> {
            var group = new BoardGroup("bpb_group", "막대 그룹", 0, true);
            entityManager.persist(group);
            for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1", AclPermission.WRITE, "2", AclPermission.COMMENT, "2").entrySet()) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(),
                        AclSubjectType.LEVEL, rule.getValue()));
            }
            var board = new Board(group, "bpb_talk", new BoardSettings("막대 게시판", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true,
                    BoardVoting.OFF, false, false, new BoardAttachments(false, 1, 1000, "", false, ImagePosition.TOP, 800, false),
                    new BoardEditor(ContentFormat.RICH, 1000)));
            entityManager.persist(board);
            var article = Article.post(board, writer, "아주 긴 글", "한 줄씩 길게 이어지는 글입니다.\n".repeat(200), false);
            entityManager.persist(article);
            article.startThread();
            return "/boards/bpb_talk/" + article.getId();
        });
    }

    private void open(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 740).setIsMobile(width < 1024).setHasTouch(width < 1024));
    }

    private Locator bar() {
        return page.locator("#phone-bar");
    }

    private int scrolled() {
        return ((Number) page.evaluate("() => Math.round(window.scrollY)")).intValue();
    }

    /** The reader moves the page by this much, down or (below 0) up. */
    private void pull(int by) {
        int to = Math.max(0, scrolled() + by);
        page.mouse().move(150, 400);
        page.mouse().wheel(0, by);
        page.waitForFunction("to => Math.abs(window.scrollY - to) < 2", to);
    }

    private void expectBarAtTheBottom() {
        assertThat(bar()).not().hasClass(Pattern.compile("is-away"));
        page.waitForFunction("() => Math.abs(document.querySelector('#phone-bar').getBoundingClientRect().bottom - window.innerHeight) < 1");
    }

    private void expectBarAway() {
        page.waitForFunction("() => document.querySelector('#phone-bar').getBoundingClientRect().top >= window.innerHeight");
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 820})
    void itGoesWhileReadingOnAndComesBackWhenThePageIsPulledUpALittle(int width) {
        open(width);
        page.navigate(post);
        expectBarAtTheBottom();
        pull(2000);
        expectBarAway();
        pull(-60);
        expectBarAtTheBottom();
        expectNoSidewaysScroll("phone bar " + width);
        pull(40);
        expectBarAway();
        pull(-60);
        expectBarAtTheBottom();
        screenshot("phone-bar-back-" + width);
        pull(-5000);
        expectBarAtTheBottom();
        // Nothing is left under it at the end of the page.
        assertThat(page.locator("body")).hasCSS("padding-bottom", "58px");
    }

    @Test
    void aPageThatMovesByItselfLeavesItAsItWas() {
        open(360);
        page.navigate(post);
        pull(2000);
        pull(-60);
        // A press that leads to another place of the page.
        page.locator("#content").click();
        page.evaluate("() => window.scrollTo(0, 2600)");
        page.waitForFunction("() => window.scrollY > 2500");
        expectBarAtTheBottom();
    }

    @Test
    void theMenuOpenedFromItLeadsBackToWhereTheReaderWas() {
        open(360);
        page.navigate(post);
        pull(2000);
        pull(-60);
        int place = scrolled();
        var toggle = page.locator("#board-menu-toggle");
        assertThat(toggle).hasText("게시판");
        toggle.click();
        assertThat(page.locator("#board-menu")).isVisible();
        assertThat(page.locator("#board-menu > .menu-name")).isInViewport();
        assertThat(scrolled()).isZero();
        expectBarAtTheBottom();
        toggle.click();
        assertThat(page.locator("#content")).isVisible();
        assertThat(scrolled()).isCloseTo(place, within(1));
        // Still under the finger.
        expectBarAtTheBottom();
    }

    @Test
    void whereThereIsNoMenuItLeadsToTheHomePageWithTheMenuOpen() {
        open(360);
        page.navigate("/login");
        assertThat(bar().locator("[aria-current]")).hasText("로그인");
        bar().getByText("게시판").click();
        assertThat(page.locator("#board-menu")).isVisible();
        assertThat(page.locator("#board-menu-toggle")).hasAttribute("aria-expanded", "true");
        assertThat(page.url()).doesNotContain("#");
    }

    @Test
    void itIsOutOfTheWayWhereSomethingIsWrittenAndOnAWideScreen() {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true).setUserAgent(PHONE));
        signInAs(WRITER, PASSWORD);
        page.navigate(post);
        // A comment: it leaves with the first press into the box and is back a moment after.
        page.locator("#content textarea:visible").first().click();
        assertThat(bar()).isHidden();
        page.evaluate("() => document.activeElement.blur()");
        assertThat(bar()).isVisible();

        for (var address : List.of("/boards/bpb_talk/write", "/messages/write")) {
            page.navigate(address);
            assertThat(page.locator("#content form").first()).isVisible();
            assertThat(bar()).isHidden();
            assertThat(page.locator("body")).hasCSS("padding-bottom", "0px");
        }
        // A phone has no message window: 쪽지 is a page like the others, with the bar.
        page.navigate("/");
        bar().locator(".message-link").click();
        assertThat(bar().locator("[aria-current]")).containsText("쪽지");
        assertThat(context.pages()).hasSize(1);
        screenshot("phone-bar-messages");

        page.setViewportSize(1280, 740);
        page.navigate("/");
        assertThat(bar()).isHidden();
        assertThat(page.locator("body")).hasCSS("padding-bottom", "0px");
    }
}
