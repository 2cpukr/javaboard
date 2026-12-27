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

import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The header on a phone in headless Chromium (site-ui/phone-header.js, user decision 2026-12-27): it comes back as soon as
 * the reader pulls the page up a little and goes when they read on, not when the page moves by itself, and the menu opened
 * from it leads back to where they were. Usernames start with "browser-header-".
 */
@BrowserTest
class PhoneHeaderBrowserTest extends BrowserTestSupport {

    private static final String WRITER = "browser-header-writer";
    private static final String PASSWORD = "Br0wser!header";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    private String post;

    @BeforeAll
    void seed() {
        var writer = members().member(WRITER, PASSWORD, "머리글보는이");
        post = transactionTemplate.execute(status -> {
            var group = new BoardGroup("bph_group", "머리글 그룹", 0, true);
            entityManager.persist(group);
            for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1", AclPermission.WRITE, "2").entrySet()) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(),
                        AclSubjectType.LEVEL, rule.getValue()));
            }
            var board = new Board(group, "bph_talk", new BoardSettings("머리글 게시판", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true,
                    BoardVoting.OFF, false, false, new BoardAttachments(false, 1, 1000, "", false, ImagePosition.TOP, 800, false),
                    new BoardEditor(ContentFormat.RICH, 1000)));
            entityManager.persist(board);
            var article = Article.post(board, writer, "아주 긴 글", "한 줄씩 길게 이어지는 글입니다.\n".repeat(200), false);
            entityManager.persist(article);
            article.startThread();
            return "/boards/bph_talk/" + article.getId();
        });
    }

    private void open(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 740).setIsMobile(width < 1024).setHasTouch(width < 1024));
    }

    private Locator header() {
        return page.locator("#site-header");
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

    private void expectHeaderAtTheTop() {
        assertThat(header()).isInViewport();
        assertThat(header().boundingBox().y).isCloseTo(0, within(0.5));
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 820})
    void itComesBackWhenThePageIsPulledUpALittle(int width) {
        open(width);
        page.navigate(post);
        pull(2000);
        assertThat(header()).not().isInViewport();
        pull(-60);
        expectHeaderAtTheTop();
        screenshot("phone-header-back-" + width);
        expectNoSidewaysScroll("header back " + width);
        // Reading on, it is out of the way again.
        pull(40);
        assertThat(header()).not().isInViewport();
        // At the top it is where it always was, and leaves with the page.
        pull(-5000);
        expectHeaderAtTheTop();
        assertThat(header()).hasCSS("position", "static");
    }

    @Test
    void itDoesNotComeOverAPageThatMovesByItself() {
        open(360);
        page.navigate(post);
        pull(2000);
        pull(-60);
        expectHeaderAtTheTop();
        // A press that leads to another place of the page.
        page.locator("#content").click();
        page.evaluate("() => window.scrollTo(0, 900)");
        assertThat(header()).not().isInViewport();
    }

    @Test
    void theMenuOpenedFromItLeadsBackToWhereTheReaderWas() {
        open(360);
        page.navigate(post);
        pull(2000);
        pull(-60);
        int place = scrolled();
        var toggle = page.locator("#board-menu-toggle");
        toggle.click();
        assertThat(page.locator("#board-menu")).isVisible();
        assertThat(page.locator("#login-card")).isInViewport();
        assertThat(scrolled()).isZero();
        expectHeaderAtTheTop();
        toggle.click();
        assertThat(page.locator("#content")).isVisible();
        assertThat(scrolled()).isCloseTo(place, within(1));
        // Still under the finger.
        expectHeaderAtTheTop();
    }

    @Test
    void itStaysAwayFromTheToolsOfAPostBeingWrittenAndFromAWideScreen() {
        open(360);
        signInAs(WRITER, PASSWORD);
        page.navigate("/boards/bph_talk/write");
        page.locator(".rich-ready .ProseMirror").fill("쓰는 글\n".repeat(120));
        page.locator(".rich-tools").scrollIntoViewIfNeeded();
        page.evaluate("() => window.scrollTo(0, 1200)");
        pull(-60);
        assertThat(header()).not().isInViewport();
        assertThat(page.locator(".rich-tools")).isInViewport();

        open(1280);
        page.navigate(post);
        pull(1500);
        pull(-60);
        assertThat(header()).not().isInViewport();
    }
}
