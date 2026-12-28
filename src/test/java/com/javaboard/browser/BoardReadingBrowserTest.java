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
import com.microsoft.playwright.Page;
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
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Reading a board in headless Chromium: "목록" opens the list as the reader left it, a title too long for the line of a
 * phone or tablet goes on to the next with its comment count and "N" beside the last word, the comment box grows with
 * what is written, and 스크랩 and 로그아웃 leave the page where it is. Usernames start with "browser-read-".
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
    /** A post only members may read. */
    private long membersPost;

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
            var members = board(group, "brr_members", 5);
            for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
                entityManager.persist(AclPolicy.allow("BOARD", String.valueOf(members.getId()), permission,
                        AclSubjectType.LEVEL, "2"));
            }
            membersPost = post(members, writer, "회원만 보는 글");
            // The last word one letter longer each time: in some titles it just fits the line, in some no longer.
            var titles = board(group, "brr_titles", 15);
            for (int letters = 1; letters <= 14; letters++) {
                post(titles, writer, "서버를 새로 맞추면서 알게 된 " + "가".repeat(letters));
            }
        });
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE code = 'brr_pages'");
        jdbcTemplate.update("UPDATE articles SET comment_count = 12, is_secret = true WHERE title LIKE '서버를 새로 맞추면서 알게 된 %'");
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
        // On to another post of the board, as from a link in one or an alert.
        page.evaluate("post => location.assign(post)", LIST + "/" + posts.get(1));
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

    @Test
    void signingOutLeavesTheReaderOnAPostEveryoneSees() {
        openDesktop();
        var post = LIST + "/" + posts.getLast();
        signInFrom(post);
        signOut(page);
        page.waitForURL("**" + post);
        assertThat(page.locator(".site-toast")).hasText("로그아웃되었습니다.");
        assertThat(page.locator("#login-card")).isVisible();
        screenshot("reading-signed-out");
        page.reload();
        assertThat(page.locator("#login-card")).isVisible();
        assertThat(page.locator(".site-toast")).hasCount(0);

        // Signed in in another tab meanwhile: 로그인 here opens the post again without asking.
        var other = context.newPage();
        other.navigate("/login");
        signIn(other);
        page.locator("#login-card a[href^='/login']").click();
        assertThat(page.locator("#profile-card")).isVisible();
        assertThat(page).hasURL(Pattern.compile(post + "$"));

        // Signed in anew in the other tab: the button here is refused, so nothing says the member is signed out.
        signOut(other);
        assertThat(other.locator(".site-toast")).hasText("로그아웃되었습니다.");
        other.navigate("/login");
        signIn(other);
        expectStatus(403);
        signOut(page);
        page.waitForURL("**/logout");
        page.navigate(post);
        assertThat(page.locator("#profile-card")).isVisible();
        assertThat(page.locator(".site-toast")).hasCount(0);
    }

    /** At once: a refusal (403) on the way would be in the browser's console, which fails the test. */
    @Test
    void signingOutOnAPostForMembersLeadsHome() {
        openDesktop();
        signInAs(READER, PASSWORD);
        page.navigate("/boards/brr_members/" + membersPost);
        signOut(page);
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
        assertThat(page.locator(".site-toast")).hasText("로그아웃되었습니다.");
        assertThat(page.locator("#login-card")).isVisible();
    }

    @Test
    void aMembersPageKeptForBackIsNotSeenAgainOnceSignedOut() {
        openDesktop();
        signInAs(READER, PASSWORD);
        page.navigate("/my/profile");
        assertThat(hidesWhenShownAgain(page)).as("still signed in: as it was left").isFalse();

        var other = context.newPage();
        other.navigate("/");
        signOut(other);
        assertThat(other.locator("#login-card")).isVisible();
        assertThat(hidesWhenShownAgain(page)).isTrue();
        page.waitForURL("**/login?next=*");
    }

    private void signInFrom(String address) {
        page.navigate(address);
        page.locator("#login-card a[href^='/login']").click();
        signIn(page);
        page.waitForURL("**" + address);
    }

    private static void signIn(Page tab) {
        tab.locator("#username").fill(READER);
        tab.locator("#password").fill(PASSWORD);
        tab.locator("#content button[type=submit]").click();
        assertThat(tab.locator("#profile-card")).isVisible();
    }

    private static void signOut(Page tab) {
        tab.locator("#profile-card form[action='/logout'] button").click();
    }

    /** Both buttons, under the post and under its comments, lead there. */
    private void expectListButtons(String address) {
        assertThat(page.locator(".list-button")).hasCount(3);
        assertThat(page.locator(".list-button").first()).hasAttribute("href", address);
        assertThat(page.locator(".list-button").last()).hasAttribute("href", address);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"phone, 360, 740", "tablet, 768, 1024"})
    @SuppressWarnings("unchecked")
    void aLongTitleGoesOnToTheNextLineWithItsLockBesideTheFirstWordAndItsMarksClearOfIt(String screen, int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height).setIsMobile(true).setHasTouch(true));
        page.navigate("/boards/brr_titles");
        screenshot("reading-long-titles-" + screen);
        expectNoSidewaysScroll("long titles, " + screen);
        var rows = (List<Map<String, Object>>) page.evaluate("""
                () => [...document.querySelectorAll(".article-row")].map(row => {
                    const line = row.querySelector(".title-line");
                    const words = [...row.querySelector(".post-title").getClientRects()];
                    const first = words[0], last = words.at(-1), lock = row.querySelector(".secret-mark").getBoundingClientRect();
                    const marks = [...row.querySelectorAll(".comment-mark, .fresh-mark")].map(mark => mark.getBoundingClientRect());
                    // On a phone the count stands at the end of the first line, clear of every word, and there is no N.
                    const phone = innerWidth < 768, count = marks[0];
                    return {
                        title: line.textContent, lines: words.length, cut: line.scrollHeight > line.clientHeight + 1,
                        beside: marks.length === 2 && lock.top < first.bottom && lock.bottom > first.top && lock.right <= first.left + 1
                            && (phone ? marks[1].width === 0 && count.top < first.bottom && words.every(word => word.right <= count.left)
                                : marks.every(mark => mark.top < last.bottom && mark.bottom > last.top && mark.left > last.left))
                    };
                })""");
        assertThat(rows).hasSize(14).allSatisfy(row -> assertThat(row).containsEntry("cut", false).containsEntry("beside", true))
                .anySatisfy(row -> assertThat(row).containsEntry("lines", 2));
    }

    /** User decision 2026-12-25: the comment count and the "N" are one size and one height, small, thin and high after the title. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"desktop, 1280, 800", "tablet, 820, 1100"})
    void theMarksAfterATitleAreOneSizeAndOneHeightSmallAndHigh(String screen, int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        page.navigate("/boards/brr_titles");
        var row = page.locator(".article-row").first();
        for (var mark : List.of(".comment-mark", ".fresh-mark")) {
            expectASmallLetterHighAfter(row.locator(".post-title"), row.locator(mark));
            assertThat(style(row.locator(mark), "fontSize")).as(mark).isEqualTo(style(row.locator(".comment-mark"), "fontSize"));
            assertThat(style(row.locator(mark), "fontWeight")).as(mark + " is thin").isEqualTo("400");
        }
        assertThat((Boolean) row.evaluate("""
                row => {
                    const middles = [".comment-mark", ".fresh-mark"].map(mark => {
                        const box = row.querySelector(mark).getBoundingClientRect();
                        return (box.top + box.bottom) / 2;
                    });
                    return Math.max(...middles) - Math.min(...middles) <= 1.5;
                }""")).as("at one height").isTrue();
    }

    /** User decision 2026-12-26: after the title it was not seen. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"desktop, 1280, 800", "phone, 360, 740"})
    void theLockOfASecretPostStandsBeforeItsTitleAsLargeAsItsLetters(String screen, int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        page.navigate("/boards/brr_titles");
        var row = page.locator(".article-row").first();
        assertThat(style(row.locator(".secret-mark"), "fontSize")).isEqualTo(style(row.locator(".post-title"), "fontSize"));
        // The top and the foot of the lock over the line the letters stand on, in letter sizes, as Korean letters have them: with this computer's own font, and with one
        // as tall over that line as the Korean font of Windows (맑은 고딕), where an icon placed by its box stands 2px too high.
        for (var font : List.of("own", "tall")) {
            var ends = (List<?>) row.evaluate("""
                    async (row, font) => {
                        if (font === "tall") {
                            const names = ["DejaVu Sans", "Liberation Sans", "Noto Sans CJK KR", "Inter", "Arial", "Helvetica"];
                            const tall = new FontFace("Tall", names.map(name => `local("${name}")`).join(", "),
                                {ascentOverride: "108.8%", descentOverride: "24.2%", lineGapOverride: "0%"});
                            document.fonts.add(await tall.load());
                            document.body.style.fontFamily = "Tall";
                        }
                        const title = row.querySelector(".post-title"), foot = document.createElement("span");
                        foot.style.display = "inline-block";
                        title.prepend(foot);
                        const line = foot.getBoundingClientRect().bottom;
                        foot.remove();
                        const lock = row.querySelector(".secret-mark svg").getBoundingClientRect(), words = title.getClientRects()[0];
                        const size = parseFloat(getComputedStyle(title).fontSize), edge = lock.height * 1.25 / 24;
                        return [(line - lock.top - edge) / size, (line - lock.bottom + edge) / size, words.left - lock.right];
                    }""", font);
            assertThat(((Number) ends.get(0)).doubleValue()).as("its top, font: " + font).isBetween(0.80, 0.93);
            assertThat(((Number) ends.get(1)).doubleValue()).as("its foot, font: " + font).isBetween(-0.15, -0.02);
            assertThat(((Number) ends.get(2)).doubleValue()).as("before the title").isGreaterThanOrEqualTo(-1);
        }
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
        // The text and its count (.comment-box).
        var whole = page.locator("#comment-form .comment-box");
        var button = page.locator("#comment-form button[type=submit]");
        if (!fieldSizing) {
            box.evaluate("box => { box.style.fieldSizing = 'fixed'; }");
        }
        var threeLines = height(whole);
        assertThat(height(button)).isEqualTo(threeLines);

        box.fill("한 줄\n".repeat(7) + "끝");
        assertThat(height(whole)).isGreaterThan(threeLines + 50);
        assertThat((Boolean) box.evaluate("box => box.scrollHeight <= box.clientHeight")).as("all of it is seen").isTrue();
        assertThat(height(button)).as("the button stays as it is").isEqualTo(threeLines);
        box.fill("줄\n".repeat(80));
        assertThat(height(whole)).as("up to 60% of the window").isCloseTo(480, within(1.0));
        box.fill("");
        assertThat(height(whole)).isCloseTo(threeLines, within(1.0));
    }

    @Test
    void aScrapLeavesThePageWhereItIs() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 500));
        signInAs(READER, PASSWORD);
        page.navigate(LIST + "/" + posts.getLast());
        var button = page.locator(".scrap-button");
        button.scrollIntoViewIfNeeded();
        // Words alone, like the ones beside it: the word tells that the post is kept, without a color of its own (user decision 2026-12-26).
        assertThat(button.locator("svg")).isHidden();
        var plain = (String) button.evaluate("element => getComputedStyle(element).backgroundColor");
        // "목록" is at both ends of the line.
        var ends = page.locator(".post-actions :is(a, button):visible");
        assertThat(ends.first()).hasText("목록");
        assertThat(ends.last()).hasText("목록");
        assertThat(ends.last()).isVisible();
        var before = button.boundingBox();
        page.evaluate("window.samePage = true");
        button.click();
        assertThat(page.locator(".site-toast")).hasText("스크랩했습니다.");
        assertThat(button).hasText("스크랩 취소");
        var after = button.boundingBox();
        assertThat(List.of(after.x + after.width, after.y)).as("the line stays").isEqualTo(List.of(before.x + before.width, before.y));
        page.mouse().move(0, 0);
        assertThat(button).hasCSS("background-color", plain);

        button.click();
        assertThat(page.locator(".site-toast")).hasText("스크랩을 취소했습니다.");
        assertThat(button).hasText("스크랩");
        assertThat(page.evaluate("window.samePage")).as("the page was not loaded again").isEqualTo(true);
        page.reload();
        assertThat(button).hasText("스크랩");
    }
}
