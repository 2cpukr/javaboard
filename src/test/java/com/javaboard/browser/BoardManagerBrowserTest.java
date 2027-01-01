package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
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
import com.javaboard.repository.board.ArticleRepository;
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

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A board's manager at work in headless Chromium: 삭제 and 확인 on the report list are all it takes, and the list stays
 * where it was; a post that cannot be deleted says why beside the button, on the list and on its own page; a question
 * that needs no answer is settled under its last comment; a post is moved from a box by its button; the menu's number goes down. Usernames start with
 * "browser-brm-".
 */
@BrowserTest
class BoardManagerBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!brm";
    private static final String REFUSED = "답글이 달린 글은 삭제할 수 없습니다.";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ArticleRepository articles;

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
            // After the other tests' groups: the home page they share has widgets for the first boards only.
            var group = new BoardGroup(code + "_group", "맡김 " + code, 9, true);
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

    /** A question that was answered and thanked for, on a 1:1 문의 board of its own for a test: its address. */
    private String thankedQuestion(String code) {
        var path = transactionTemplate.execute(status -> {
            var group = new BoardGroup(code + "_group", "맡김 " + code, 9, true);
            entityManager.persist(group);
            var board = new Board(group, code, new BoardSettings("맡김 문의", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true));
            entityManager.persist(board);
            for (var permission : List.of(AclPermission.LIST, AclPermission.READ, AclPermission.COMMENT, AclPermission.MANAGE)) {
                entityManager.persist(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission, AclSubjectType.USER,
                        String.valueOf(manager.getId())));
            }
            var question = Article.post(board, writer, "배송 문의", "언제 오나요?", false);
            entityManager.persist(question);
            question.startThread();
            entityManager.persist(ArticleComment.on(question, reporter, "오늘 발송했습니다."));
            entityManager.persist(ArticleComment.on(question, writer, "감사합니다!"));
            articles.addComments(board.getId(), question.getId(), 2);
            return "/boards/" + code + "/" + question.getId();
        });
        jdbcTemplate.update("UPDATE boards SET skin = 'inquiry', secret_mode = 'ALWAYS', list_scope = 'OWN' WHERE code = ?", code);
        return path;
    }

    private Locator row(String title) {
        return page.locator(".report-row:has-text('" + title + "')");
    }

    private Locator waiting(String board) {
        return page.locator("#board-todos a[href^='/boards/" + board + "/'] .board-todo");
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

        var third = row("신고된 글 3").locator(".report-delete");
        // Pressing it would bring it into view first: that is not the list moving.
        third.scrollIntoViewIfNeeded();
        var before = scrolled();
        assertThat(before).as("down the list").isGreaterThan(300);
        third.click();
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
        assertThat(row("신고된 글 2").locator(".report-handled")).containsText("맡은이");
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

    @ParameterizedTest(name = "phone: {0}")
    @ValueSource(booleans = {false, true})
    void aQuestionThatNeedsNoAnswerIsSettledUnderItsLastComment(boolean phone) {
        var board = phone ? "brm_ask_phone" : "brm_ask";
        var question = thankedQuestion(board);
        openPage(phone
                ? new Browser.NewContextOptions().setViewportSize(360, 640).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 640));
        var browserAsked = new ArrayList<String>();
        page.onDialog(dialog -> browserAsked.add(dialog.type()));
        signInAs(manager.getUsername(), PASSWORD);
        page.navigate(question);
        assertThat(waiting(board)).containsText("1");
        var button = page.locator(".settle-button");
        assertThat(button).containsText("답변 완료로");
        assertThat(page.locator(".comment").last().locator(".settle-button")).hasCount(1);
        button.scrollIntoViewIfNeeded();
        expectNoSidewaysScroll("question");
        screenshot(phone ? "question-settle-phone" : "question-settle");

        // Half an answer is not lost to the button.
        var answer = page.locator("#comment-form textarea");
        answer.fill("네, 또 필요하면");
        button.click();
        assertThat(page.locator(".ask-box")).containsText("쓰던 댓글이 지워집니다. 계속할까요?");
        page.locator(".ask-box-no").click();
        assertThat(answer).hasValue("네, 또 필요하면");
        assertThat(button).containsText("답변 완료로");

        var before = scrolled();
        button.click();
        agree();
        assertThat(page.locator(".site-toast")).hasText("답변 완료로 바꿨습니다.");
        assertThat(button).containsText("답변 대기로");
        assertThat(waiting(board)).hasCount(0);
        assertThat(scrolled()).as("the page is where it was").isCloseTo(before, within(2.0));
        assertThat(answer).hasValue("");

        button.click();
        assertThat(button).containsText("답변 완료로");
        assertThat(waiting(board)).containsText("1");
        assertThat(browserAsked).as("the browser itself asked nothing").isEmpty();
    }

    /** A name, its count and the board's name on one line; what the list holds is behind the question mark on a phone. */
    @ParameterizedTest(name = "phone: {0}")
    @ValueSource(booleans = {false, true})
    void theNameOfTheWaitingListIsOneLine(boolean phone) {
        var board = phone ? "brm_wait_phone" : "brm_wait";
        thankedQuestion(board);
        openPage(phone
                ? new Browser.NewContextOptions().setViewportSize(360, 640).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 640));
        signInAs(manager.getUsername(), PASSWORD);
        page.navigate("/boards/" + board + "/waiting");
        var name = page.locator("#board-title");
        var note = page.locator("#waiting-note");
        assertThat(name).containsText("답변 대기 1");
        assertThat(name.boundingBox().height).as("one line").isLessThan(50);
        expectNoSidewaysScroll("waiting");
        if (phone) {
            var mark = page.locator(".press-note-ask").boundingBox();
            var link = page.locator("a.at-name").boundingBox();
            assertThat(link.x).as("the board's name after the question mark").isGreaterThan(mark.x + mark.width);
            assertThat(link.x + link.width).as("off the edge").isLessThan(352);
            assertThat(note).isHidden();
            page.locator(".press-note-ask").click();
            assertThat(note.boundingBox().y).as("under the name").isGreaterThan(name.boundingBox().y + 30).isLessThan(60);
        }
        assertThat(note).isVisible();
        screenshot(phone ? "waiting-phone" : "waiting");
    }

    /** 복사·이동 asks in a box by its button and the post stays in view (the wish of 2026-12-26). */
    @ParameterizedTest(name = "phone: {0}")
    @ValueSource(booleans = {false, true})
    void aPostIsMovedFromABoxByTheButtonWithThePostStillInView(boolean phone) {
        var from = phone ? "brm_from_phone" : "brm_from";
        var to = phone ? "brm_to_phone" : "brm_to";
        reportedPosts(from, 2);
        reportedPosts(to, 0);
        openPage(phone
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        signInAs(manager.getUsername(), PASSWORD);
        page.navigate("/boards/" + from);
        page.locator("a:has-text('신고된 글 2')").first().click();
        page.waitForURL(Pattern.compile(".*/boards/" + from + "/[0-9]+.*"));
        var post = page.url();
        openMore();
        var button = page.locator(".copy-link");
        var box = page.locator(".ask-box");

        button.click();
        assertThat(box).containsText("신고된 글 2");
        assertThat(page.locator("h1:has-text('신고된 글 2')")).isVisible();
        assertThat(box.locator("input[value=true]")).isChecked();
        var at = button.boundingBox();
        var asked = box.boundingBox();
        assertThat(Math.min(Math.abs(asked.y - at.y - at.height), Math.abs(at.y - asked.y - asked.height)))
                .as("beside the button").isLessThan(12);
        expectNoSidewaysScroll("board-copy-box");
        screenshot(phone ? "board-copy-box-phone" : "board-copy-box");
        page.keyboard().press("Escape");
        assertThat(box).hasCount(0);
        assertThat(page.url()).isEqualTo(post);

        // Nothing chosen: the box waits.
        button.click();
        box.locator("select").selectOption("");
        agree();
        assertThat(box).isVisible();
        box.locator("select").selectOption(to);
        agree();
        page.waitForURL(Pattern.compile(".*/boards/" + to + "/[0-9]+$"));
        assertThat(page.locator("h1:has-text('신고된 글 2')")).isVisible();
    }

    /** User decision 2026-12-29: what only managers may do is on a line of its own, on a phone too (2026-12-30: nothing behind "…"). */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void whatOnlyManagersMayDoIsOnALineOfItsOwn(boolean phone) {
        var board = phone ? "brm_line_phone" : "brm_line";
        reportedPosts(board, 1);
        openPage(phone
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        signInAs(manager.getUsername(), PASSWORD);
        page.navigate("/boards/" + board);
        page.locator("a:has-text('신고된 글 1')").first().click();
        page.waitForURL(Pattern.compile(".*/boards/" + board + "/[0-9]+.*"));
        var line = page.locator(".post-admin");
        assertThat(line).isVisible();
        assertThat(page.locator(".post-end .more-button")).hasCount(0);
        assertThat(line.locator(".admin-only-mark")).hasCount(1);
        assertThat(page.locator(".post-actions .delete-button")).hasCount(0);
        var above = page.locator(".post-actions .list-button:visible").first().boundingBox();
        for (var button : List.of(".delete-button", ".notice-button", ".secret-button")) {
            assertThat(line.locator(button)).isVisible();
            assertThat(line.locator(button).boundingBox().y).as(button).isGreaterThanOrEqualTo(above.y + above.height);
        }
        expectNoSidewaysScroll("post-admin-line");
        screenshot(phone ? "post-admin-line-phone" : "post-admin-line");
    }

    @Test
    void aPostWithAReplySaysBesideTheButtonWhyItCannotBeMoved() {
        reportedPosts("brm_stay", 1);
        reportedPosts("brm_stay_to", 0);
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        signInAs(manager.getUsername(), PASSWORD);
        page.navigate("/boards/brm_stay");
        page.locator("a:has-text('신고된 글 1')").first().click();
        page.waitForURL(Pattern.compile(".*/boards/brm_stay/[0-9]+.*"));
        var post = page.url();
        expectStatus(409);
        page.locator(".copy-link").click();
        page.locator(".ask-box select").selectOption("brm_stay_to");
        agree();
        assertThat(page.locator(".site-toast")).containsText("답글이 달린 글은");
        expectBeside(page.locator(".copy-link"));
        assertThat(page.url()).isEqualTo(post);
    }
}
