package com.javaboard.browser;

import com.javaboard.domain.collection.SiteCollectionManager;
import com.javaboard.repository.collection.SiteCollectionManagerRepository;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.member.MemberBioSwitch;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.file.Path;
import java.sql.Timestamp;
import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * 마이페이지: going from one page to another, all the words over them and the first card stay at the same place, on a laptop
 * and on a phone, in one line, and their text is as large as the text of the other pages (0.875rem). The first page
 * shows the newest of each list, 내 정보 changes a thing in its row, and the search of the scraps opens without moving
 * the list. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class MyPagesBrowserTest extends CollectionBrowserTestSupport {

    private static final String PASSWORD = "Br0wser!pages";
    private static final List<String> PATHS = List.of("/my", "/my/boards", "/my/articles", "/my/comments", "/my/scraps", "/my/profile",
            "/my/profile?edit=nickname", "/my/collection", "/my/collection/add", "/my/collection/look", "/my/moum", "/my/points", "/my/points/gift",
            "/my/blocks", "/my/reports", "/my/sign-ins", "/my/withdraw");

    @Autowired
    private SiteCollectionManagerRepository siteManagers;

    @BeforeAll
    void seed() {
        var member = members().member("brm-member", PASSWORD, "한줄메뉴");
        siteSettings().put("point.enabled", "true");
        siteSettings().put("point.gift_enabled", "true");
        siteSettings().put(CollectionSwitch.KEY, "true");
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        siteSettings().put(MemberBioSwitch.KEY, "true");
        siteManagers.save(new SiteCollectionManager(member.getId()));
        boards("brm", "마이페이지 그룹");
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE code = 'brm_open'");
        openPage(new Browser.NewContextOptions());
        signInAs("brm-member", PASSWORD);
        for (int post = 1; post <= 4; post++) {
            write("brm_open", "마이페이지 글 " + post, null);
        }
        // One's own post has no 스크랩 button; which posts were kept does not matter here.
        jdbcTemplate.update("INSERT INTO article_scraps (user_id, board_id, article_id, created_at) "
                + "SELECT author_id, board_id, id, created_at FROM articles WHERE author_id = ? ORDER BY id", member.getId());
        closePageAndCheckTheConsole();

        // Two comments on posts with a short and a long title; the older one shows its whole date.
        members().member("brm-commenter", PASSWORD, "댓글단이");
        openPage(new Browser.NewContextOptions());
        signInAs("brm-commenter", PASSWORD);
        for (var title : List.of("짧은 제목", "휴대폰과 노트북의 한 줄에 다 들어가지 않을 만큼 길게 쓴 이 글의 제목입니다. 뒤는 점으로 줄여 보입니다")) {
            write("brm_open", title, null);
            page.locator("#comment-form textarea").fill("이 글에 단 댓글입니다. ".repeat(12));
            page.locator("#comment-form button[type=submit]").click();
            assertThat(page.locator("#comments")).containsText("이 글에 단 댓글입니다.");
        }
        closePageAndCheckTheConsole();
        jdbcTemplate.update("UPDATE article_comments SET created_at = ? WHERE author_id = ? AND id = (SELECT MAX(id) FROM article_comments)",
                Timestamp.valueOf("2020-01-02 03:04:05"), members().id("brm-commenter"));
    }

    @AfterAll
    void switchBack() {
        siteSettings().put(SiteCollectionSwitch.KEY, "false");
        siteSettings().put("point.gift_enabled", "false");
        siteSettings().put("point.enabled", "false");
    }

    /** The line's x, y and height, the x of each word in sight, and the y of what follows them. */
    private record Place(double x, double y, double height, List<?> words, double card) {
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"laptop, 1215, 640", "phone, 390, 844", "small-phone, 320, 640"})
    void theWordsAndTheCardStayWhereTheyAre(String screen, int width, int height) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        signInAs("brm-member", PASSWORD);
        Place first = null;
        for (var path : PATHS) {
            page.navigate(path);
            assertThat(page.locator(".my-tabs > a[aria-current=page]").count()).as(path + ": one chosen").isEqualTo(1);
            assertThat(((Number) page.evaluate("new Set([...document.querySelectorAll('.my-tabs > a:not([aria-current])')].filter(word => innerWidth >= 1024 || !word.matches('.page-name'))"
                    + ".map(word => getComputedStyle(word).color)).size")).intValue()).as(path + ": tones of the others").isEqualTo(1);
            var tabs = page.locator(".my-tabs").boundingBox();
            var place = new Place(tabs.x, tabs.y, tabs.height, (List<?>) page.evaluate("""
                    [...document.querySelectorAll('.my-tabs > a')].filter(word => word.getClientRects().length)
                        .map(word => Math.round(word.getBoundingClientRect().x))"""), page.locator(".my-tabs ~ *:not(.page-side):visible").first().boundingBox().y);
            assertThat(place.words()).as(path + ": every word").hasSize(7);
            first = first == null ? place : first;
            assertThat(place.x()).as(path + ": left").isCloseTo(first.x(), within(0.5));
            assertThat(place.y()).as(path + ": top").isCloseTo(first.y(), within(0.5));
            assertThat(place.height()).as(path + ": height").isCloseTo(first.height(), within(0.5));
            assertThat(place.words()).as(path + ": each word").isEqualTo(first.words());
            assertThat(place.card()).as(path + ": the card").isCloseTo(first.card(), within(0.5));
            assertThat((List<?>) page.evaluate("""
                    [...document.querySelectorAll('.my-tabs > a, .my-fact, .my-row-form, .my-label, .my-line')]
                        .filter(text => innerWidth > 350 && getComputedStyle(text).fontSize !== '14px')
                        .map(text => text.textContent.trim())""")).as(path + ": text of another size").isEmpty();
            assertThat((List<?>) page.evaluate("""
                    [...document.querySelectorAll('.my-tabs ~ *')].filter(box => box.getClientRects().length)
                        .map((box, i, all) => i === 0 || all[i - 1].matches('.sc-tabs') // whose words stand on the box under them, as 마이페이지's own
                            ? null : box.getBoundingClientRect().top - all[i - 1].getBoundingClientRect().bottom).filter(gap => gap !== null)
                        .filter(gap => innerWidth < 1024 ? gap < 0 : Math.abs(gap - parseFloat(getComputedStyle(document.documentElement).fontSize)) > 0.5)"""))
                    .as(path + ": boxes further apart or closer than elsewhere").isEmpty();
            expectNoSidewaysScroll(path);
            screenshot("my-pages-" + screen + path.substring(3).replaceAll("[/?=]", "-"));
        }
        assertThat(((Number) page.evaluate("new Set([...document.querySelectorAll('.my-tabs > a')]"
                + ".map(word => Math.round(word.getBoundingClientRect().y))).size")).intValue())
                .as("lines of words, the first of a phone's being the page's name").isEqualTo(width < 1024 ? 2 : 1);
    }

    /** A phone shows three rows of a list, so that every box is a flick away; a laptop shows the four boxes two by two. The
        name of a box opens its page, where a board's name and its count stay apart. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"laptop, 1215, 640, 4, 2", "phone, 390, 844, 3, 1"})
    void theFirstPageShowsTheNewestOfEachListInItsBox(String screen, int width, int height, int rows, int columns) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, height));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my");
        for (var box : List.of("#my-articles", "#my-scraps")) {
            assertThat(page.locator(box + " li:visible")).hasCount(rows);
            assertThat(page.locator(box + " li").first()).containsText("마이페이지 글 4");
        }
        // A phone's page begins with who the member is: the face, the name and the points, without the other facts.
        assertThat(page.locator("#my-info .my-fact:visible")).hasCount(columns == 1 ? 0 : page.locator("#my-info .my-fact").count());
        assertThat(((Number) page.evaluate("new Set([...document.querySelectorAll('.my-boxes > section')]"
                + ".map(box => Math.round(box.getBoundingClientRect().x))).size")).intValue()).as("columns").isEqualTo(columns);
        page.locator("#my-articles-title a").click();
        page.waitForURL("**/my/articles");
        assertThat(((Number) page.evaluate("""
                Math.min(...[...document.querySelectorAll('.search-tabs > a')].map(tab => {
                    const count = tab.lastElementChild, name = count.previousElementSibling?.firstChild ?? tab.firstChild;
                    const word = document.createRange();
                    word.setStart(name, 0);
                    word.setEnd(name, name.data.trimEnd().length);
                    return count.getBoundingClientRect().left - word.getBoundingClientRect().right;
                }))""")).doubleValue()).as("between a board's name and its count").isGreaterThan(2);
    }

    /** The box AI shows its two parts without a press, beside each other on a laptop and under each other on a phone; the tick is
        saved at once, and the member is back at the box. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"laptop, 1215, 640, true", "phone, 390, 844, false", "small-phone, 320, 640, false"})
    void theBoxAiIsAlwaysOpen(String screen, int width, int height, boolean beside) {
        siteSettings().put("mcp.member_enabled", "true");
        try {
            openPage(new Browser.NewContextOptions().setViewportSize(width, height));
            signInAs("brm-member", PASSWORD);
            page.navigate("/my/profile");
            var parts = page.locator("#my-ai .my-ai-part");
            assertThat(parts).hasCount(2);
            assertThat(page.locator("#ai-member-url")).isVisible();
            assertThat(page.locator("#ai-copy")).isVisible();
            assertThat(page.locator("#ai-apps")).hasCount(0);
            var connect = parts.first().boundingBox();
            var hide = parts.last().boundingBox();
            assertThat(hide.y < connect.y + connect.height).as("beside each other").isEqualTo(beside);
            assertThat((List<?>) page.evaluate("""
                    [...document.querySelectorAll('#my-ai .my-ai-part *')].filter(text => text.textContent.trim()
                        && innerWidth > 350 && getComputedStyle(text).fontSize !== '14px').map(text => text.textContent.trim())"""))
                    .as("text of another size").isEmpty();
            expectNoSidewaysScroll("/my/profile");
            page.locator("#my-ai").screenshot(new Locator.ScreenshotOptions()
                    .setPath(Path.of("build/browser-screenshots/my-ai-" + screen + ".png")));
            for (var hidden : List.of(true, false)) {
                page.waitForNavigation(() -> page.locator("#ai-hide").click());
                assertThat(page.url()).endsWith("/my/profile?saved#my-ai");
                assertThat(page.locator("#ai-hide")).isChecked(
                        new LocatorAssertions.IsCheckedOptions().setChecked(hidden));
            }
        } finally {
            siteSettings().put("mcp.member_enabled", "false");
        }
    }

    /** Who the member is and what they sign in with stand beside each other on a laptop and under each other on a phone, and nothing twice. */
    @ParameterizedTest(name = "{0} px")
    @CsvSource({"1215, 2", "390, 1"})
    void theProfileStandsBesideTheAccount(int width, int columns) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/profile");
        assertThat(page.locator("#my-profile #row-nickname .my-fact-now")).hasText("한줄메뉴");
        assertThat(page.locator("#my-profile #row-bio")).isVisible();
        assertThat(page.locator("#my-level .my-fact-now")).hasText("Lv 2");
        assertThat(page.locator("#my-account #my-username .my-fact-now")).hasText("brm-member");
        assertThat(page.locator("#my-account #row-email")).isVisible();
        assertThat(page.locator("#my-devices #my-sign-ins-link")).isVisible();
        assertThat(page.locator("#my-withdraw #withdraw-link")).isVisible();
        assertThat(page.locator(".my-fact-now").getByText("한줄메뉴", new Locator.GetByTextOptions().setExact(true))).hasCount(1);
        var profile = page.locator("#my-profile").boundingBox();
        var account = page.locator("#my-account").boundingBox();
        var devices = page.locator("#my-devices").boundingBox();
        var above = columns == 2 ? profile : devices;
        assertThat(page.locator("#my-withdraw").boundingBox().y).as("a box of its own, the last of its column")
                .isGreaterThan(above.y + above.height);
        assertThat(account.x >= profile.x + profile.width ? 2 : 1).as("columns").isEqualTo(columns);
        if (columns == 2) {
            assertThat(account.y).isCloseTo(profile.y, within(0.5));
        }
    }

    /** A press puts the row's form in its place, one at a time, and 취소 puts back what is stored and the row. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 390})
    void aRowOpensItsFormInItsPlaceAndCancelClosesIt(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/profile");
        var nickname = page.locator("#row-nickname");
        var place = nickname.boundingBox();
        var value = nickname.locator(".my-fact-now").boundingBox().x;
        nickname.locator("summary").click();
        assertThat(page.locator("#nickname")).isFocused();
        var name = nickname.locator("label").first().boundingBox();
        assertThat(name.y + name.height / 2).as("on the line of the row").isBetween(place.y, place.y + place.height);
        assertThat(page.locator("#nickname").boundingBox().x).as("where the value was").isCloseTo(value, within(0.5));
        page.locator("#nickname").fill("안쓸닉네임");

        page.locator("#row-email > summary").click();
        assertThat(page.locator("#email")).isFocused();
        assertThat(page.locator("#nickname")).isHidden();
        page.locator("#row-email .my-row-close").click();
        assertThat(page.locator("#email")).isHidden();
        assertThat(page.locator("#row-email > summary")).isFocused();

        nickname.locator("summary").click();
        nickname.locator(".my-row-close").click();
        assertThat(nickname.boundingBox().height).as("as it was").isCloseTo(place.height, within(0.5));
        nickname.locator("summary").click();
        assertThat(page.locator("#nickname")).hasValue("한줄메뉴");
    }

    /**
     * Saving a row loads the page again, and so does Back: what is stored is shown, and what was typed in another row is
     * still in its box, until 취소 takes it out.
     */
    @Test
    void whatIsTypedInARowOutlivesTheSaveOfAnother() {
        openPage(new Browser.NewContextOptions());
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/profile");
        page.locator("#row-nickname > summary").click();
        page.locator("#nickname").fill("쓰던닉네임");
        page.locator("#row-bio > summary").click();
        page.locator("#bio-content").fill("처음 쓴 소개");
        page.locator("#save-bio").click();
        assertThat(page.locator("#row-bio .my-fact-now")).containsText("처음 쓴 소개");
        page.locator("#row-nickname > summary").click();
        assertThat(page.locator("#nickname")).hasValue("쓰던닉네임");

        jdbcTemplate.update("UPDATE member_bios SET content = '다른 곳에서 고친 소개' WHERE user_id = ?", members().id("brm-member"));
        showAgain(page);
        assertThat(page.locator("#row-bio .my-fact-now")).containsText("다른 곳에서 고친 소개");
        assertThat(page.locator("#bio-content")).hasValue("다른 곳에서 고친 소개");
        page.locator("#row-nickname > summary").click();
        assertThat(page.locator("#nickname")).hasValue("쓰던닉네임");
        page.locator("#row-nickname .my-row-close").click();
        page.locator("#row-nickname > summary").click();
        assertThat(page.locator("#nickname")).hasValue("한줄메뉴");
    }

    /** 자기소개 as plain text or in the web editor: the words go along, 취소 puts back what is stored, and the popup shows it formatted. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 390})
    void theProfileTextIsWrittenInTheWebEditorToo(int width) {
        jdbcTemplate.update("DELETE FROM member_bios WHERE user_id = ?", members().id("brm-member"));
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/profile");
        var row = page.locator("#row-bio");
        var editor = row.locator(".rich-input");
        row.locator("summary").click();
        row.getByText("텍스트", new Locator.GetByTextOptions().setExact(true)).click();
        page.locator("#bio-content").fill("편집기로 갈 글");
        row.getByText("웹편집기").click();
        assertThat(page.locator("#bio-content")).isHidden();
        assertThat(editor).hasText("편집기로 갈 글");
        assertThat(row.locator(".char-count:visible")).containsText("8 / 200");
        var box = page.locator("#my-profile").boundingBox();
        assertThat(editor.boundingBox().width).as("as wide as the box").isGreaterThan(box.width - 50);

        row.locator(".my-row-close").click();
        row.locator("summary").click();
        assertThat(row.locator("textarea:visible, .rich-input:visible")).hasCount(1);
        assertThat(row.locator("form")).not().containsText("편집기로 갈 글");

        row.getByText("웹편집기").click();
        editor.click();
        page.keyboard().type("굵은 소개 " + width);
        page.keyboard().press("ControlOrMeta+a");
        page.keyboard().press("ControlOrMeta+b");
        page.locator("#bio-open").setChecked(true);
        page.locator("#save-bio").click();
        assertThat(row.locator(".my-fact-now")).hasText("굵은 소개 " + width);
        row.locator("summary").click();
        assertThat(editor).isFocused();
        assertThat(editor.locator("strong")).hasText("굵은 소개 " + width);

        // Back to plain text keeps the words.
        row.getByText("텍스트", new Locator.GetByTextOptions().setExact(true)).click();
        assertThat(page.locator("#bio-content")).hasValue("굵은 소개 " + width);

        var key = jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = 'brm-member'", String.class);
        page.evaluate("""
                key => { const button = document.createElement("button"); button.id = "show"; button.className = "member-name"; button.textContent = "한줄메뉴";
                    button.dataset.memberProfile = `/members/${key}/profile`; document.querySelector("main").prepend(button); }""", key);
        page.locator("#show").click();
        page.getByText("프로필 보기", new Page.GetByTextOptions().setExact(true)).click();
        assertThat(page.locator("dialog[open] .member-profile-text strong")).hasText("굵은 소개 " + width);
    }

    /** Left or refused, what was written is there on Back. A password does not even wait, though it was being shown. */
    @Test
    void whatWasWrittenIsThereOnBack() {
        openPage(new Browser.NewContextOptions());
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/profile");
        page.locator("#row-nickname > summary").click();
        page.locator("#nickname").fill("쓰던닉네임");
        page.locator("#row-email > summary").click();
        page.locator("#email-password").fill("쓰던 비밀번호");
        page.locator("#row-email .password-reveal-button").click();
        page.navigate("/");
        assertThat(typedAndWaiting(page)).contains("쓰던닉네임").doesNotContain("쓰던 비밀번호");
        comeBack(page);
        page.locator("#row-nickname > summary").click();
        assertThat(page.locator("#nickname")).hasValue("쓰던닉네임");
        assertThat(page.locator("#email-password")).hasValue("");

        page.locator("#nickname").fill("brm-member");
        page.locator("#save-nickname").click();
        assertThat(page.locator("#row-nickname")).containsText("아이디와 다른 닉네임을 써 주세요");
        comeBack(page);
        page.locator("#row-nickname > summary").click();
        assertThat(page.locator("#nickname")).hasValue("brm-member");
    }

    /** What was typed goes with the one who typed it: it does not wait in the tab, nor is it put in the page of who signs in next. */
    @Test
    void whatWasTypedIsNotShownToTheNextOne() {
        members().member("brm-next", PASSWORD, "다음사람");
        openPage(new Browser.NewContextOptions());
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/profile");
        page.locator("#row-nickname > summary").click();
        page.locator("#nickname").fill("앞사람이쓰던닉네임");
        page.navigate("/my");
        assertThat(typedAndWaiting(page)).contains("앞사람이쓰던닉네임");
        page.evaluate("document.querySelector(\"form[action$='/logout']\").requestSubmit()");
        page.waitForURL(url -> !url.contains("/my"));
        assertThat(typedAndWaiting(page)).isEmpty();
        signInAs("brm-next", PASSWORD);
        page.navigate("/my/profile");
        page.locator("#row-nickname > summary").click();
        assertThat(page.locator("#nickname")).hasValue("다음사람");
    }

    /** A comment stands beside its post and board on a laptop, under them and further in on a phone; the date never covers a long title. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 640, 390, 320})
    void aCommentStandsBesideItsPostOrUnderItOnAPhone(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-commenter", PASSWORD);
        page.navigate("/my/comments");
        assertThat(page.locator(".activity-comment")).hasCount(2);
        double left = 0;
        for (var row : page.locator(".activity-comment").all()) {
            var title = row.locator(".activity-title").boundingBox();
            var board = row.locator(".activity-board").boundingBox();
            var text = row.locator(".activity-text").boundingBox();
            var date = row.locator("> :last-child").boundingBox();
            if (width < 640) {
                assertThat(text.y).as("under the post").isGreaterThanOrEqualTo(title.y + title.height);
                assertThat(text.x).as("further in").isGreaterThan(title.x + 15);
                assertThat(board.x + board.width).as("the date after the board").isLessThan(date.x);
            } else {
                assertThat(text.x).as("beside the post").isGreaterThan(Math.max(title.x + title.width, board.x + board.width));
                assertThat(text.y).as("on the line of the title").isCloseTo(title.y, within(1.0));
                assertThat(text.x + text.width).as("the date after the comment").isLessThan(date.x);
            }
            assertThat(row.locator(".activity-date")).hasCSS("font-size", "12px");
            assertThat(row.locator(".activity-board")).hasCSS("font-size", "12px");
            assertThat(date.y).as("the date at the top of the title's line").isBetween(title.y, title.y + 4);
            assertThat(date.y + date.height / 2).as("over its middle").isLessThan(title.y + title.height / 2 - 1);
            assertThat(left == 0 ? text.x : left).as("the comments start on one line").isCloseTo(text.x, within(0.5));
            left = text.x;
        }
        expectNoSidewaysScroll("comments " + width);
        screenshot("my-pages-comments-" + width);
    }

    /** The board's name after a post is as small and as high as on the home page: the size of the comment count, raised over the title's middle. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/my/articles", "/my/scraps"})
    void theBoardAfterAPostIsSmallAndRaised(String path) {
        openPage(new Browser.NewContextOptions().setViewportSize(1215, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate(path);
        var board = page.locator(".activity-row .recent-board").first();
        assertThat(board).hasCSS("font-size", "10px");
        var name = board.boundingBox();
        var title = page.locator(".activity-row .activity-title").first().boundingBox();
        assertThat(name.y + name.height / 2).as("over the middle of the title").isLessThan(title.y + title.height / 2 - 2);
        assertThat(name.x - title.x - title.width).as("right after the title").isBetween(4.0, 8.0);
    }

    /** One line under the counts per board (a phone's page has none) and none between the rows, which are as low as the home page's on a laptop and tall enough for a finger on a phone. */
    @ParameterizedTest(name = "{0} {1} px")
    @CsvSource({"/my/articles, 1215", "/my/scraps, 1215", "/my/comments, 1215", "/my/articles, 390", "/my/scraps, 390", "/my/comments, 390"})
    void theOnlyLineIsUnderTheCounts(String path, int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs(path.endsWith("comments") ? "brm-commenter" : "brm-member", PASSWORD);
        page.navigate(path);
        assertThat(page.locator(".my-list-head")).hasCSS("border-bottom-width", width < 1024 ? "0px" : "1px");
        if (width >= 1024) {
            expectTheLineFromSideToSide(".my-list-head");
        }
        var rows = page.locator(".activity-row").all();
        assertThat(rows).hasSizeGreaterThan(1);
        for (var row : rows) {
            assertThat(row).hasCSS("border-top-width", "0px");
            if (!path.endsWith("comments")) {
                assertThat(row.boundingBox().height).as("height of a row").isBetween(width < 640 ? 44.0 : 29.0, width < 640 ? 80.0 : 31.0);
            }
        }
        expectNoSidewaysScroll(path + " " + width);
    }

    /** The line under this row goes from one side of its box to the other, but for the box's own border. */
    private void expectTheLineFromSideToSide(String row) {
        var line = page.locator(row).boundingBox();
        var card = page.locator(".my-card").first().boundingBox();
        assertThat(line.x).as("where the line starts").isCloseTo(card.x, within(1.5));
        assertThat(line.x + line.width).as("where the line ends").isCloseTo(card.x + card.width, within(1.5));
    }

    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 390})
    void theLineOverThePointsGoesFromSideToSide(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/points");
        expectTheLineFromSideToSide(".my-points-head");
        expectNoSidewaysScroll("points " + width);
    }

    /** On a phone the day is under what the points were for, without the time; a computer tells the time and what was left. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 639, 360})
    void aPhoneTellsOnlyTheDayOfPoints(int width) {
        boolean phone = width < 640;
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/points");
        var row = page.locator(".my-points li.my-point-row").first();
        var date = row.locator(".my-point-time");
        assertThat(date).hasCSS("font-size", "12px");
        assertThat(date.innerText().strip()).matches(phone ? "\\d\\d-\\d\\d" : "\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d");
        assertThat(row.locator(".my-point-left").isVisible()).as("what was left").isEqualTo(!phone);
        assertThat(page.locator(".my-point-names").isVisible()).as("names of the columns").isEqualTo(!phone);
        var what = row.locator(".my-point-what").boundingBox();
        var day = date.boundingBox();
        if (phone) {
            assertThat(day.y).as("under what it was for").isGreaterThanOrEqualTo(what.y + what.height);
            assertThat(day.x).as("in line with it").isCloseTo(what.x, within(0.5));
        } else {
            assertThat(day.x + day.width).as("before what it was for").isLessThan(what.x);
        }
        expectNoSidewaysScroll("points " + width);
    }

    /** Every date is as small as the marks beside a title, and stands at the top of its line, not in the middle. */
    @ParameterizedTest(name = "{0} {1} px")
    @CsvSource({"/my, 1215", "/my/articles, 1215", "/my/scraps, 1215", "/my/points, 1215", "/my, 390"})
    void theDatesAreSmallAndAtTheTop(String path, int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate(path);
        assertThat(page.locator(".row-date").first()).isVisible();
        for (var date : page.locator(".row-date:visible").all()) {
            assertThat(date).hasCSS("font-size", "12px");
            var place = date.boundingBox();
            var line = date.locator("xpath=..").boundingBox();
            assertThat(place.y + place.height / 2).as("over the middle of the line").isLessThan(line.y + line.height / 2 - 1);
        }
        expectNoSidewaysScroll(path + " dates " + width);
    }

    /** The titles are written as on the home page: as large, as heavy and as dark. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/my/articles", "/my/comments", "/my/scraps"})
    void theTitlesLookLikeThoseOfTheHomePage(String path) {
        openPage(new Browser.NewContextOptions().setViewportSize(1215, 844));
        signInAs(path.endsWith("comments") ? "brm-commenter" : "brm-member", PASSWORD);
        var look = "title => { const css = getComputedStyle(title); return [css.color, css.fontSize, css.fontWeight].join(' '); }";
        page.navigate("/");
        var home = page.locator("#recent-posts .recent-list a:not(.read-post) .post-title");
        var expected = home.count() > 0 ? home.first().evaluate(look) : null;
        assertThat(expected).as("a post not yet read on the home page").isNotNull();
        page.navigate(path);
        assertThat(page.locator(".activity-title").first().evaluate(look)).isEqualTo(expected);
    }

    /** A post opened once is grey among the member's posts and scraps, as on the home page; the others stay as they were. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/my/articles", "/my/scraps"})
    void aPostThatWasReadIsGrey(String path) {
        openPage(new Browser.NewContextOptions().setViewportSize(1215, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate(path);
        var color = "title => getComputedStyle(title).color";
        var titles = page.locator(".activity-row .activity-title");
        var unread = titles.nth(1).evaluate(color);
        titles.first().click();
        page.waitForURL("**/boards/**");
        page.navigate("/");
        var home = page.locator("#recent-posts .read-post .post-title");
        assertThat(home).hasCount(1);
        var read = home.evaluate(color);
        page.navigate(path);
        assertThat(titles.first().evaluate(color)).as("read").isEqualTo(read).isNotEqualTo(unread);
        assertThat(titles.nth(1).evaluate(color)).as("not read").isEqualTo(unread);
    }

    /** The trash can of each scrap stands apart from its date, under the magnifier whatever the date's length, and deletes only once agreed. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 390, 320})
    void theTrashCanStandsApartFromTheDateAndAsks(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/scraps");
        page.locator(".activity-row > span.shrink-0").first().evaluate("date => date.textContent = '2020-01-02'");
        var glass = page.locator(".search-open svg").boundingBox();
        for (var row : page.locator(".activity-row").all()) {
            var can = row.locator(".scrap-delete svg").boundingBox();
            if (width >= 640) { // A phone has the date under the title.
                var date = row.locator("> span.shrink-0").boundingBox();
                assertThat(can.x - date.x - date.width).as("apart from the date").isGreaterThan(20);
            }
            assertThat(can.x + can.width).as("under the magnifier").isCloseTo(glass.x + glass.width, within(2.0));
        }
        expectNoSidewaysScroll("scraps " + width);
        screenshot("my-pages-scraps-" + width);
        page.locator(".scrap-delete").first().click();
        assertThat(page.locator(".ask-box")).containsText("이 스크랩을 삭제할까요?");
        page.locator(".ask-box-no").click();
        assertThat(page.locator(".ask-box")).hasCount(0);
        assertThat(page.locator(".activity-row")).hasCount(4);
    }

    /** The magnifier stands at the end of the head row; its box opens there, at most half as wide on a laptop, and the list stays where it is. */
    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {1215, 390})
    void theSearchOfTheScrapsOpensWithoutMovingTheList(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 844));
        signInAs("brm-member", PASSWORD);
        page.navigate("/my/scraps");
        var top = page.locator(".my-rows").boundingBox().y;
        assertThat(page.locator("#search-fold")).isHidden();
        var glass = page.locator(".search-open svg").boundingBox();
        var row = page.locator(".activity-row").first().boundingBox();
        assertThat(glass.x + glass.width).as("over the ends of the rows").isCloseTo(row.x + row.width, within(2.0));
        page.locator(".search-open").click();
        assertThat(page.locator("#search-query")).isFocused();
        assertThat(page.locator(".search-close svg").boundingBox().x).as("closes where it opened").isCloseTo(glass.x, within(0.5));
        assertThat(page.locator(".my-rows").boundingBox().y).as("the list").isCloseTo(top, within(0.5));
        var share = page.locator("#search-fold").boundingBox().width / page.locator(".search-bar").boundingBox().width;
        assertThat(share).as("share of the row").isBetween(width < 640 ? 0.85 : 0.4, width < 640 ? 1.05 : 0.51);
        expectNoSidewaysScroll("search " + width);
        page.locator("#search-query").fill("글 2");
        page.keyboard().press("Enter");
        page.waitForURL("**/my/scraps?q=*");
        assertThat(page.locator(".activity-row")).hasCount(1);
        assertThat(page.locator(".search-result")).containsText("검색 결과");
        assertThat(page.locator(".my-rows").boundingBox().y).as("the list of what was found").isCloseTo(top, within(0.5));
        screenshot("my-pages-search-" + width);
    }
}
