package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.report.BoardReport;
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
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A board's manager at work in headless Chromium: 삭제 and 확인 on the report list are all it takes, and the list stays
 * where it was; a post that cannot be deleted says why beside the button, on the list and on its own page; the menu's
 * number goes down. Usernames start with "browser-brm-".
 */
@BrowserTest
class BoardManagerBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!brm";
    private static final String REFUSED = "답글이 달린 글은 삭제할 수 없습니다.";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    private User writer;
    private User manager;
    private User reporter;

    @BeforeAll
    void seed() {
        writer = members().member("browser-brm-writer", null, "맡김글쓴이");
        reporter = members().member("browser-brm-reporter", null, "맡김신고인");
        manager = members().member("browser-brm-manager", PASSWORD, "맡은이");
    }

    /** A board of its own for a test, with this many reported posts; the oldest one has a reply. */
    private void reportedPosts(String code, int count) {
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup(code + "_group", "맡김 " + code, 0, true);
            entityManager.persist(group);
            var board = new Board(group, code, new BoardSettings("맡김 게시판", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0,
                    true, BoardVoting.OFF, true));
            entityManager.persist(board);
            var id = String.valueOf(board.getId());
            for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
                entityManager.persist(AclPolicy.allow("BOARD", id, permission, AclSubjectType.LEVEL, "1"));
            }
            entityManager.persist(AclPolicy.allow("BOARD", id, AclPermission.MANAGE, AclSubjectType.USER,
                    String.valueOf(manager.getId())));
            for (int i = 1; i <= count; i++) {
                var article = Article.post(board, writer, "신고된 글 " + i, "본문", false);
                entityManager.persist(article);
                article.startThread();
                if (i == 1) {
                    entityManager.persist(Article.reply(article, writer, "답글", "본문", "00"));
                }
                entityManager.persist(BoardReport.of(article, reporter.getId(), "스팸·광고", null));
            }
        });
    }

    private Locator row(String title) {
        return page.locator(".report-row:has-text('" + title + "')");
    }

    private Locator waiting(String board) {
        return page.locator("#board-menu a[href='/boards/" + board + "'] .board-todo");
    }

    private double scrolled() {
        return ((Number) page.evaluate("window.scrollY")).doubleValue();
    }

    /** The note is right under (or above) the button that was pressed. */
    private void expectBeside(Locator button) {
        var note = page.locator(".site-toast").boundingBox();
        var at = button.boundingBox();
        assertThat(Math.min(Math.abs(note.y - at.y - at.height), Math.abs(at.y - note.y - note.height))).as("beside the button")
                .isLessThan(12);
    }

    @ParameterizedTest(name = "phone: {0}")
    @ValueSource(booleans = {false, true})
    void twoPressesDeleteWhatWasReportedAndTheListStaysWhereItWas(boolean phone) {
        var board = phone ? "brm_list_phone" : "brm_list";
        reportedPosts(board, 8);
        openPage(phone
                ? new Browser.NewContextOptions().setViewportSize(360, 640).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 640));
        signInAs(manager.getUsername(), PASSWORD);
        page.navigate("/boards/" + board + "/reports");
        assertThat(waiting(board)).containsText("8");
        var buttons = row("신고된 글 8").locator("button");
        assertThat(buttons).hasText(new String[] {"삭제", "보류", "조치 불필요", "처리 완료"});
        for (var button : buttons.all()) {
            assertThat(button.boundingBox().y).as("one line").isCloseTo(buttons.first().boundingBox().y, within(1.0));
        }
        expectNoSidewaysScroll("board-reports");
        screenshot(phone ? "board-reports-phone" : "board-reports");

        page.evaluate("window.samePage = true");
        expectStatus(409);
        var refused = row("신고된 글 1").locator(".report-delete");
        refused.click();
        agree();
        assertThat(page.locator(".site-toast")).hasText(REFUSED);
        expectBeside(refused);
        assertThat(page.evaluate("window.samePage")).as("the page was not loaded again").isEqualTo(true);
        assertThat(row("신고된 글 1")).isVisible();

        var before = scrolled();
        assertThat(before).as("down the list").isGreaterThan(300);
        row("신고된 글 3").locator(".report-delete").click();
        agree();
        assertThat(row("신고된 글 3")).hasCount(0);
        assertThat(page.locator(".site-toast")).hasText("게시글을 삭제하고 처리 완료로 바꿨습니다.");
        assertThat(waiting(board)).containsText("7");
        assertThat(scrolled()).as("the list is where it was, one row shorter").isGreaterThan(before - 260);

        row("신고된 글 2").locator(".report-status-button[value=NO_ACTION]").click();
        assertThat(row("신고된 글 2")).hasCount(0);
        assertThat(page.locator(".site-toast")).hasText("조치 불필요로 바꿨습니다.");
        assertThat(waiting(board)).containsText("6");
        page.locator(".report-status-tab[data-status=NO_ACTION]").click();
        assertThat(row("신고된 글 2").locator(".report-handled")).containsText("맡은이 · ");
    }

    @Test
    void onThePostARefusalStaysOnThePageAndADeletionGoesBackToTheReports() {
        reportedPosts("brm_post", 3);
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        signInAs(manager.getUsername(), PASSWORD);
        page.navigate("/boards/brm_post/reports");
        row("신고된 글 1").locator("a.report-summary").click();
        page.waitForURL(Pattern.compile(".*/boards/brm_post/[0-9]+$"));
        var post = page.url();
        expectStatus(409);
        page.locator(".delete-button").click();
        agree();
        assertThat(page.locator(".site-toast")).hasText(REFUSED);
        expectBeside(page.locator(".delete-button"));
        assertThat(page.url()).isEqualTo(post);
        assertThat(page.locator("#content")).containsText("신고된 글 1");
        screenshot("post-delete-refused");

        page.locator("a.list-button").first().click();
        page.waitForURL("**/boards/brm_post/reports");
        row("신고된 글 2").locator("a.report-summary").click();
        page.waitForURL(Pattern.compile(".*/boards/brm_post/[0-9]+$"));
        page.locator(".delete-button").click();
        agree();
        page.waitForURL("**/boards/brm_post/reports?deleted");
        assertThat(page.locator(".site-toast")).hasText("글을 삭제했습니다.");
        assertThat(row("신고된 글 2")).hasCount(0);
        assertThat(waiting("brm_post")).containsText("2");
    }
}
