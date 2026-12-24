package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Reading a board in headless Chromium: "목록" opens the list as the reader left it, a title too long for the line of a
 * phone or tablet goes on to the next with its comment count and "N" beside the last word, the comment box grows with
 * what is written, and 스크랩 leaves the page where it is. Usernames start with "browser-read-".
 */
@BrowserTest
class BoardReadingBrowserTest extends BrowserTestSupport {

    private static final String READER = "browser-read-reader";
    private static final String PASSWORD = "Br0wser!read";
    private static final String LIST = "/boards/brr_pages";

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    /** The posts of {@link #LIST}, oldest first: the first two are on its second page. */
    private final List<Long> posts = new ArrayList<>();

    @BeforeAll
    void seed() {
        members().member(READER, PASSWORD, "읽는이");
        var writer = members().member("browser-read-writer", null, "읽기글쓴이");
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("brr_group", "읽기 그룹", 0, true);
            entityManager.persist(group);
            for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1", AclPermission.COMMENT, "2").entrySet()) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(),
                        AclSubjectType.LEVEL, rule.getValue()));
            }
            var pages = board(group, "brr_pages", 5);
            for (int i = 1; i <= 7; i++) {
                posts.add(post(pages, writer, i + "번째 글"));
            }
            // The last word one letter longer each time: in some titles it just fits the line, in some no longer.
            var titles = board(group, "brr_titles", 15);
            for (int letters = 1; letters <= 14; letters++) {
                post(titles, writer, "서버를 새로 맞추면서 알게 된 " + "가".repeat(letters));
            }
        });
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE code = 'brr_pages'");
        jdbcTemplate.update("UPDATE articles SET comment_count = 12 WHERE title LIKE '서버를 새로 맞추면서 알게 된 %'");
    }

    private Board board(BoardGroup group, String code, int pageSize) {
        var board = new Board(group, code, new BoardSettings("읽기 " + code.substring(4), null, pageSize,
                DeletedCommentDisplay.SHOW_TEXT, 0, true));
        entityManager.persist(board);
        return board;
    }

    private long post(Board board, User writer, String title) {
        var article = Article.post(board, writer, title, "본문", false);
        entityManager.persist(article);
        article.startThread();
        return article.getId();
    }

    private void openDesktop() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
    }

    private static double height(Locator element) {
        return element.boundingBox().height;
    }

    @Test
    void theListButtonsOpenTheListAsTheReaderLeftIt() {
        openDesktop();
        var secondPage = LIST + "?page=2";
        page.navigate(secondPage);
        page.locator(".article-row a:has-text('1번째 글')").click();
        page.waitForURL("**" + LIST + "/" + posts.getFirst());
        expectListButtons(secondPage);
        page.locator(".previous-link").click();
        page.waitForURL("**" + LIST + "/" + posts.get(1));
        expectListButtons(secondPage);
        screenshot("reading-list-buttons");

        // Signing in to comment comes back to the post, and commenting opens it again.
        page.locator("#content a[href='/login']").first().click();
        page.locator("#username").fill(READER);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL("**" + LIST + "/" + posts.get(1));
        expectListButtons(secondPage);
        page.locator("#comment-form-content").fill("목록으로 돌아가기");
        page.locator("#comment-form button[type=submit]").click();
        page.waitForURL("**" + LIST + "/" + posts.get(1) + "?c=*");
        expectListButtons(secondPage);
        page.locator(".list-button").last().click();
        page.waitForURL("**" + secondPage);

        page.navigate(LIST + "/" + posts.getFirst());
        expectListButtons(LIST);
    }

    /** Both buttons, under the post and beside the posts before and after it, lead there. */
    private void expectListButtons(String address) {
        assertThat(page.locator(".list-button")).hasCount(2);
        assertThat(page.locator(".list-button").first()).hasAttribute("href", address);
        assertThat(page.locator(".list-button").last()).hasAttribute("href", address);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"phone, 360, 740", "tablet, 768, 1024"})
    @SuppressWarnings("unchecked")
    void aLongTitleGoesOnToTheNextLineWithItsMarksBesideTheLastWord(String screen, int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height).setIsMobile(true).setHasTouch(true));
        page.navigate("/boards/brr_titles");
        screenshot("reading-long-titles-" + screen);
        expectNoSidewaysScroll("long titles, " + screen);
        var rows = (List<Map<String, Object>>) page.evaluate("""
                () => [...document.querySelectorAll(".article-row")].map(row => {
                    const line = row.querySelector(".title-line");
                    const words = [...row.querySelector(".post-title").getClientRects()];
                    const last = words.at(-1);
                    const marks = [...row.querySelectorAll(".comment-mark, .fresh-mark")].map(mark => mark.getBoundingClientRect());
                    return {
                        title: line.textContent, lines: words.length, cut: line.scrollHeight > line.clientHeight + 1,
                        beside: marks.length === 2
                            && marks.every(mark => mark.top < last.bottom && mark.bottom > last.top && mark.left > last.left)
                    };
                })""");
        assertThat(rows).hasSize(14).allSatisfy(row -> assertThat(row).containsEntry("cut", false).containsEntry("beside", true))
                .anySatisfy(row -> assertThat(row).containsEntry("lines", 2));
    }

    @ParameterizedTest(name = "the browser grows it: {0}")
    @ValueSource(booleans = {true, false})
    void theCommentBoxGrowsWithWhatIsWritten(boolean fieldSizing) {
        openDesktop();
        if (!fieldSizing) {
            page.addInitScript("CSS.supports = () => false;");
        }
        signInAs(READER, PASSWORD);
        page.navigate(LIST + "/" + posts.getFirst());
        var box = page.locator("#comment-form-content");
        var button = page.locator("#comment-form button[type=submit]");
        if (!fieldSizing) {
            box.evaluate("box => { box.style.fieldSizing = 'fixed'; }");
        }
        var threeLines = height(box);
        assertThat(height(button)).isEqualTo(threeLines);

        box.fill("한 줄\n".repeat(7) + "끝");
        assertThat(height(box)).isGreaterThan(threeLines + 50);
        assertThat((Boolean) box.evaluate("box => box.scrollHeight <= box.clientHeight")).as("all of it is seen").isTrue();
        assertThat(height(button)).as("the button stays as it is").isEqualTo(threeLines);
        box.fill("줄\n".repeat(80));
        assertThat(height(box)).as("up to 60% of the window").isCloseTo(480, within(1.0));
        box.fill("");
        assertThat(height(box)).isCloseTo(threeLines, within(1.0));
    }

    @Test
    void aScrapLeavesThePageWhereItIs() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 500));
        signInAs(READER, PASSWORD);
        page.navigate(LIST + "/" + posts.getLast());
        var button = page.locator(".scrap-button");
        button.scrollIntoViewIfNeeded();
        var before = button.boundingBox();
        page.evaluate("window.samePage = true");
        button.click();
        assertThat(page.locator(".site-toast")).hasText("스크랩했습니다.");
        assertThat(button).hasAttribute("aria-pressed", "true");
        var after = button.boundingBox();
        assertThat(List.of(after.x, after.y, after.width)).isEqualTo(List.of(before.x, before.y, before.width));

        button.click();
        assertThat(page.locator(".site-toast")).hasText("스크랩을 취소했습니다.");
        assertThat(button).hasAttribute("aria-pressed", "false");
        assertThat(page.evaluate("window.samePage")).as("the page was not loaded again").isEqualTo(true);
        page.reload();
        assertThat(button).hasAttribute("aria-pressed", "false");
    }
}
