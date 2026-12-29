package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.board.comment.CommentPageSize;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.WaitUntilState;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * For those who read a lot, in headless Chromium: what came since a post was read shows in its list and at its head
 * (site-ui/read-posts.js), comments seen on their post are no news any more, 최근 게시글 keeps its page while posts are read
 * from it, and a phone's home page cuts no title. Usernames start with "browser-seen-".
 */
@BrowserTest
class ReadPostsBrowserTest extends BrowserTestSupport {

    private static final String READER = "browser-seen-reader";
    private static final String WRITER = "browser-seen-writer";
    private static final String PASSWORD = "Br0wser!seen";
    private static final String LIST = "/boards/bsn_board";
    private static final Pattern NUMBER = Pattern.compile("(\\d+)$");
    private static final Pattern READ_POST = Pattern.compile("\\bread-post\\b");
    /** The browser keeps read posts by their numbers, 256 together (site-ui/read-posts.js); far above the test's own. */
    private static final int YEARS_OF_POSTS = 10_000;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    private HttpClient writer;

    @BeforeAll
    void seed() throws Exception {
        members().member(READER, PASSWORD, "다읽는이");
        var author = members().member(WRITER, PASSWORD, "다읽글쓴이");
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("bsn_group", "다읽기 그룹", 0, true);
            entityManager.persist(group);
            for (var rule : Map.of(AclPermission.LIST, "1", AclPermission.READ, "1", AclPermission.WRITE, "2",
                    AclPermission.COMMENT, "2").entrySet()) {
                entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), rule.getKey(),
                        AclSubjectType.LEVEL, rule.getValue()));
            }
            var board = board(group, "bsn_board", "다읽기 게시판");
            var under = board(group, "bsn_under", "글 아래 목록 게시판");
            under.changeListUnderPost(true);
            // Two pages of 최근 게시글, whatever else the context's other classes wrote before.
            for (int i = 1; i <= 25; i++) {
                var post = Article.post(i <= 5 ? under : board, author, "이어 볼 글 " + i + "번", "본문", false);
                entityManager.persist(post);
                post.startThread();
            }
        });
        writer = browser();
        loginMember(writer, WRITER, PASSWORD);
    }

    private Board board(BoardGroup group, String code, String name) {
        var board = new Board(group, code, new BoardSettings(name, null, 30, DeletedCommentDisplay.SHOW_TEXT, 0, true));
        entityManager.persist(board);
        return board;
    }

    @AfterEach
    void restoreSettings() {
        siteSettings().restore();
    }

    private void openDesktop() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
    }

    private void openPhone() {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
    }

    /** A new post's address. */
    private String write(HttpClient client, String title) throws Exception {
        return location(submitForm(client, LIST + "/write", LIST + "/write", Map.of("title", title, "content", "본문")));
    }

    /** The id of a new comment on the post. */
    private long comment(HttpClient client, String post, String content) throws Exception {
        var number = NUMBER.matcher(location(submitForm(client, post, post + "/comments", Map.of("content", content))));
        assertThat(number.find()).isTrue();
        return Long.parseLong(number.group(1));
    }

    private long reply(HttpClient client, String post, long parent, String content) throws Exception {
        var number = NUMBER.matcher(location(submitForm(client, post, post + "/comments",
                Map.of("content", content, "parentId", String.valueOf(parent)))));
        assertThat(number.find()).isTrue();
        return Long.parseLong(number.group(1));
    }

    /** The post's line in the list the page shows. */
    private Locator row(String post) {
        return page.locator(".article-row:has(a[href='" + post + "'])");
    }

    /** A page shown before its marks are made shows the read titles dark, with their "N", for a moment at every move. */
    @Test
    void aPageIsFirstShownWithItsReadPostsMarked() throws Exception {
        var post = write(writer, "처음부터 흐린 제목");
        openDesktop();
        signInAs(READER, PASSWORD);
        page.navigate(post);
        var late = new ArrayList<Route>();
        page.route("**/site-ui/read-posts*", late::add);
        for (var path : List.of("/", "/recent", LIST, post)) {
            page.navigate(path, new Page.NavigateOptions().setWaitUntil(WaitUntilState.COMMIT));
            page.waitForTimeout(300);
            late.forEach(Route::resume);
            late.clear();
            page.waitForFunction("() => performance.getEntriesByName('first-contentful-paint').length > 0");
            assertThat((Boolean) page.evaluate("""
                    () => performance.getEntriesByName("first-contentful-paint")[0].startTime
                        > performance.getEntriesByType("resource").find(file => file.name.includes("/read-posts")).responseEnd"""))
                    .as(path + " waits for the script that marks").isTrue();
        }
    }

    @Test
    void aReadPostSaysInItsListAndAtItsHeadWhatCameSince() throws Exception {
        var post = write(writer, "댓글이 더 달릴 글");
        comment(writer, post, "읽기 전부터 있던 댓글");
        openDesktop();
        signInAs(READER, PASSWORD);
        page.navigate(LIST);
        assertThat(row(post).locator(".fresh-mark")).hasText("N");
        row(post).locator("a").click();
        page.waitForURL("**" + post);
        // Not read before: the site's own marks, and nothing at the head.
        assertThat(page.locator(".comment .fresh-mark")).hasCount(1);
        expectASmallLetterHighAfter(page.locator(".comment .comment-author").first(), page.locator(".comment .fresh-mark"));
        assertThat(page.locator("[data-new-comments]:visible")).hasCount(0);
        page.locator(".list-button").first().click();
        page.waitForURL("**" + LIST);
        assertThat(row(post).locator(".fresh-mark")).hasCount(0);
        assertThat(row(post).locator("a")).hasClass(READ_POST);

        long first = comment(writer, post, "읽은 뒤에 달린 댓글 하나");
        comment(writer, post, "읽은 뒤에 달린 댓글 둘");
        page.reload();
        assertThat(row(post).locator(".since-mark")).hasText("+2");
        assertThat(row(post).locator(".fresh-mark")).hasCount(0);
        screenshot("read-posts-list");
        row(post).locator("a").click();
        page.waitForURL("**" + post);
        assertThat(page.locator(".comment .fresh-mark")).hasCount(2);
        assertThat(page.locator(".comment-author + .fresh-mark")).hasCount(2); // After the name, where the site's own are.
        assertThat(page.locator("[data-new-comments]:visible a")).hasText("새 댓글 2");
        screenshot("read-posts-post");
        page.locator("[data-new-comments]:visible a").click();
        // Shown like the comment of a notification, on the same page (site-ui/comments.js).
        assertThat(page.locator("#comment-" + first)).hasClass(Pattern.compile("\\bis-arrived\\b"));
        assertThat(page.locator("#comment-" + first)).isInViewport();
        assertThat(page).hasURL(Pattern.compile(post + "$"));

        // One's own comment opens the page again: the same visit, and one's own is not new.
        page.locator("#comment-form-content").fill("읽은 사람의 댓글");
        page.locator("#comment-form button[type=submit]").click();
        page.waitForURL("**" + post + "?c=*");
        assertThat(page.locator(".comment .fresh-mark")).hasCount(2);
        assertThat(page.locator("[data-new-comments]:visible a")).hasText("새 댓글 2");

        page.locator(".list-button").first().click();
        page.waitForURL("**" + LIST);
        assertThat(row(post).locator(".comment-mark")).hasText("[4]");
        assertThat(row(post).locator(".since-mark, .fresh-mark")).hasCount(0);
        row(post).locator("a").click();
        page.waitForURL("**" + post);
        // Opened anew: all of it was seen.
        assertThat(page.locator("[data-new-comments]:visible")).hasCount(0);
        assertThat(page.locator(".comment .fresh-mark")).hasCount(0);
    }

    @Test
    void aNewCommentOnAnotherCommentPageIsGoneToAndStaysMarkedThere() throws Exception {
        siteSettings().set(CommentPageSize.KEY, 5);
        var post = write(writer, "댓글이 여러 쪽인 글");
        for (int i = 1; i <= 5; i++) {
            comment(writer, post, i + "번째 댓글입니다");
        }
        openDesktop();
        page.navigate(post);
        assertThat(page.locator(".comment")).hasCount(5);
        long next = comment(writer, post, "다음 쪽의 첫 댓글");
        page.navigate(LIST);
        page.navigate(post);
        assertThat(page.locator(".comment .fresh-mark")).hasCount(0);
        page.locator("[data-new-comments]:visible a:text-is('새 댓글 1')").click();
        page.waitForURL("**" + post + "?c=" + next);
        assertThat(page.locator(".comment")).hasCount(1);
        assertThat(page.locator("#comment-" + next + " .fresh-mark")).hasText("N");
        assertThat(page.locator("[data-new-comments]:visible a")).hasText("새 댓글 1");
    }

    /** "새 댓글 1/4": from one new comment to the next, over the comment pages, until the last. */
    @Test
    void aButtonLeadsFromOneNewCommentToTheNextOverTheCommentPages() throws Exception {
        siteSettings().set(CommentPageSize.KEY, 5);
        var post = write(writer, "새 댓글을 이어 보는 글");
        long parent = comment(writer, post, "읽기 전부터 있던 첫 댓글");
        for (int i = 1; i <= 3; i++) {
            comment(writer, post, "읽기 전부터 있던 댓글 " + i + "\n이어지는 줄".repeat(20));
        }
        openDesktop();
        page.navigate(post);
        long last = comment(writer, post, "첫 쪽의 마지막 댓글");
        long over = comment(writer, post, "다음 쪽의 첫 댓글");
        long end = comment(writer, post, "다음 쪽의 둘째 댓글" + "\n이어지는 줄".repeat(20));
        long reply = reply(writer, post, parent, "첫 댓글에 달린 답글");
        page.navigate(LIST);
        page.navigate(post);
        var button = page.locator("[data-next-new]");
        assertThat(page.locator("[data-new-comments]:visible a")).hasText("새 댓글 4");
        assertThat(button).isHidden();

        page.locator("[data-new-comments]:visible a").click();
        assertThat(page.locator("#comment-" + reply)).isInViewport();
        assertThat(button).hasText("새 댓글 1/4");
        screenshot("new-comments-first");
        button.click();
        assertThat(page.locator("#comment-" + last)).hasClass(Pattern.compile("\\bis-arrived\\b"));
        assertThat(page.locator("#comment-" + last)).isInViewport();
        assertThat(button).hasText("새 댓글 2/4");
        assertThat(page).hasURL(Pattern.compile(post + "$"));

        button.click();
        page.waitForURL("**" + post + "?c=" + over);
        assertThat(page.locator("#comment-" + over)).isInViewport();
        assertThat(button).hasText("새 댓글 3/4");
        button.click();
        assertThat(page.locator("#comment-" + end)).isInViewport();
        // Nothing left to lead to.
        assertThat(button).isHidden();
        // Opened again by itself, the page is no part of the way any more.
        page.navigate(post + "?c=" + over);
        assertThat(button).isHidden();
    }

    @Test
    void theButtonStaysInPlaceOnAPhoneAndIsNotThereForOneNewComment() throws Exception {
        var post = write(writer, "폰으로 새 댓글을 보는 글");
        comment(writer, post, "읽기 전부터 있던 댓글");
        openPhone();
        page.navigate(post);
        comment(writer, post, "하나뿐인 새 댓글");
        page.navigate(LIST);
        page.navigate(post);
        // Beside the count, not at the post's head (user decision 2026-12-27).
        assertThat(page.locator("#comments-title [data-new-comments]")).isVisible();
        assertThat(page.locator("[data-new-comments]:visible")).hasCount(1);
        page.locator("[data-new-comments]:visible a:text-is('새 댓글 1')").click();
        assertThat(page.locator(".next-new")).isHidden();

        for (int i = 1; i <= 3; i++) {
            comment(writer, post, "긴 새 댓글 " + i + "\n이어지는 줄".repeat(30));
        }
        page.navigate(LIST);
        page.navigate(post);
        page.locator("[data-new-comments]:visible a:text-is('새 댓글 3')").click();
        var button = page.locator("[data-next-new]");
        var first = button.boundingBox();
        assertThat(first.y + first.height).as("at the foot of the screen, over the bar")
                .isCloseTo(page.locator("#phone-bar").boundingBox().y - 15, within(2.0));
        assertThat(first.x + first.width).as("inside the page").isLessThanOrEqualTo(360);
        screenshot("new-comments-phone");
        button.click();
        assertThat(button).hasText("새 댓글 2/3");
        assertThat(button.boundingBox().y).as("where the thumb is").isCloseTo(first.y, within(1.0));
        expectNoSidewaysScroll("post with new comments");
    }

    /** Not only what came to this page: the first of them all is on an earlier one. */
    @Test
    void fromALaterCommentPageTheWayStartsAtTheFirstNewComment() throws Exception {
        siteSettings().set(CommentPageSize.KEY, 5);
        var post = write(writer, "뒤쪽부터 열어 보는 글");
        long parent = comment(writer, post, "읽기 전부터 있던 댓글");
        for (int i = 1; i <= 5; i++) {
            comment(writer, post, "읽기 전부터 있던 다른 댓글 " + i);
        }
        openDesktop();
        page.navigate(post);
        long reply = reply(writer, post, parent, "첫 쪽에 새로 달린 답글");
        long later = comment(writer, post, "둘째 쪽에 새로 달린 댓글");
        page.navigate(LIST);
        page.navigate(post + "?c=" + later);
        page.locator("[data-new-comments]:visible a:text-is('새 댓글 2')").click();
        page.waitForURL("**" + post + "?c=" + reply);
        assertThat(page.locator("[data-next-new]")).hasText("새 댓글 1/2");
        page.locator("[data-next-new]").click();
        page.waitForURL("**" + post + "?c=" + later);
        assertThat(page.locator("[data-next-new]")).isHidden();
    }

    @Test
    void aListLeftOpenShowsWhatIsReadInAnotherTab() throws Exception {
        var post = write(writer, "다른 탭에서 읽는 글");
        openDesktop();
        page.navigate(LIST);
        assertThat(row(post).locator(".fresh-mark")).hasText("N");
        context.newPage().navigate(post);
        assertThat(row(post).locator("a")).hasClass(READ_POST);
        assertThat(row(post).locator(".fresh-mark")).hasCount(0);
    }

    @Test
    void aPostReadLongAgoIsStillKnownAndTheOldestAreForgottenOnlyWhenTheBrowserIsFull() throws Exception {
        var first = write(writer, "오래전에 읽은 글");
        var next = write(writer, "저장 공간이 꽉 찬 뒤에 읽을 글");
        openDesktop();
        page.navigate(first);
        int latest = readUntilTheBrowserIsFull();
        comment(writer, first, "한참 뒤에 달린 댓글");
        page.navigate(LIST);
        assertThat(row(first).locator(".since-mark")).hasText("+1");

        page.navigate(next);
        page.navigate(LIST);
        assertThat(row(next).locator("a")).hasClass(READ_POST);
        assertThat(keeps(YEARS_OF_POSTS)).as("the oldest made room").isFalse();
        assertThat(keeps(latest)).as("the latest are still there").isTrue();
    }

    private boolean keeps(int part) {
        return (Boolean) page.evaluate("part => localStorage.getItem(`javaboard-read-${part}`) !== null", part);
    }

    /** As after many years: posts are read until the browser refuses the site one character more. Its last 256 posts. */
    private int readUntilTheBrowserIsFull() {
        return (Integer) page.evaluate("""
                first => {
                    const refused = (key, value) => {
                        try {
                            localStorage.setItem(key, value);
                            return false;
                        } catch {
                            return true;
                        }
                    };
                    const read = part => JSON.stringify(Array.from({length: 256}, (_, i) => [part * 256 + i, 9, 99999]));
                    let part = first;
                    while (!refused(`javaboard-read-${part}`, read(part))) {
                        part++;
                    }
                    let rest = "";
                    for (let more = 4096; more >= 1; more /= 2) {
                        while (!refused("rest", rest + "x".repeat(more))) {
                            rest += "x".repeat(more);
                        }
                    }
                    return part - 1;
                }""", YEARS_OF_POSTS);
    }

    @Test
    void aBrowserThatKeepsNothingShowsTheSitesOwnMarks() throws Exception {
        var post = write(writer, "저장이 막힌 브라우저로 읽는 글");
        for (var storage : List.of(
                "Object.defineProperty(window, 'localStorage', {get() { throw new DOMException('off', 'SecurityError'); }})",
                "Storage.prototype.setItem = () => { throw new DOMException('no room', 'QuotaExceededError'); }")) {
            openDesktop();
            context.addInitScript(storage);
            page.navigate(post);
            page.navigate(LIST);
            assertThat(row(post).locator(".fresh-mark")).hasText("N");
            closePageAndCheckTheConsole();
        }
    }

    @Test
    void commentsSeenOnTheirPostAreNoNewsAnyMore() throws Exception {
        var reader = browser();
        loginMember(reader, READER, PASSWORD);
        var post = write(reader, "알림이 올 글");
        comment(writer, post, "알림이 오는 댓글 하나");
        comment(writer, post, "알림이 오는 댓글 둘");
        openDesktop();
        signInAs(READER, PASSWORD);
        page.locator("#login-alert button").first().click();
        var bell = page.locator("#profile-card [data-notification-badge]");
        assertThat(bell).hasText("2");
        page.waitForResponse("**/notifications/read?ids=*", () -> page.navigate(post));
        assertThat(bell).isHidden();
        page.navigate("/");
        assertThat(bell).isHidden();
    }

    @Test
    void theRecentPostsKeepTheirPageWhilePostsAreReadFromThem() {
        openDesktop();
        var secondPage = "/recent?page=2";
        page.navigate("/");
        page.locator("#recent-posts-title a").click();
        page.locator("a[href='" + secondPage + "']").first().click();
        page.waitForURL("**" + secondPage);
        screenshot("read-posts-recent");
        page.locator(".article-row a").first().click();
        page.waitForURL("**/boards/**");
        expectListButtons(secondPage);
        page.locator(".list-button").first().click();
        page.waitForURL("**" + secondPage);

        // A board with its list under the post: 최근 게시글 again, until another post of that list is opened.
        var under = page.locator(".article-row a[href^='/boards/bsn_under/']").first();
        for (int next = 3; under.count() == 0; next++) {
            page.navigate("/recent?page=" + next);
        }
        var came = page.url().substring(page.url().indexOf("/recent"));
        under.click();
        page.waitForURL("**/boards/bsn_under/*");
        expectListButtons(came);
        page.locator(".board-list-box .article-row a").last().click();
        assertThat(page.locator(".list-button").first()).hasAttribute("href", "/boards/bsn_under");
    }

    @Test
    void aPostDeletedOnItsPageGoesBackToTheRecentPosts() throws Exception {
        var reader = browser();
        loginMember(reader, READER, PASSWORD);
        var post = write(reader, "최근 게시글에서 열어 지울 글");
        openDesktop();
        signInAs(READER, PASSWORD);
        page.navigate("/recent");
        row(post).locator("a").first().click();
        page.waitForURL("**" + post);
        page.locator(".delete-button").click();
        agree();
        page.waitForURL("**/recent?deleted");
        assertThat(page.locator(".site-toast")).hasText("글을 삭제했습니다.");
        assertThat(row(post)).hasCount(0);
    }

    private void expectListButtons(String address) {
        for (var button : page.locator(".list-button").all()) {
            assertThat(button).hasAttribute("href", address);
        }
    }

    @Test
    void aPhonesHomePageCutsNoTitle() throws Exception {
        var title = "휴대폰 첫 화면에서도 끝까지 보여야 하는 아주 긴 제목의 글입니다";
        var post = write(writer, title);
        openPhone();
        page.navigate("/");
        var line = page.locator(".recent-list a[href='" + post + "'] .title-line");
        assertThat(line).containsText(title);
        assertThat((Boolean) line.evaluate("line => line.scrollHeight <= line.clientHeight + 1 && line.clientHeight > 40"))
                .as("two lines, none cut").isTrue();
        assertThat(page.locator(".recent-list a[href='" + post + "']")).containsText("다읽기 게시판 다읽글쓴이");
        expectNoSidewaysScroll("home page with a long title");
        screenshot("read-posts-home-phone");
    }
}
