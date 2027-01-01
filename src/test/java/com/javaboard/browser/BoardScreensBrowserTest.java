package com.javaboard.browser;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.BoardVoting;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.board.skin.OneLineBoardSkin;
import com.javaboard.service.board.skin.JobBoardSkin;
import com.javaboard.service.market.MarketBoardSkin;
import com.javaboard.service.qna.QnaBoardSkin;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.javaboard.service.member.MemberBioSwitch;
import com.javaboard.service.member.icon.MemberIconSettings;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.support.TestPictures;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A member's board journey in headless Chromium on a small phone and on a desktop: open the board from the home page,
 * write a post, reply to it, comment on the reply and answer the comment (the "답글" button opens its form), see the
 * reply threaded under the post in the list, and delete after the confirm box (ask-box.js). Nothing scrolls sideways. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class BoardScreensBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!board";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BoardGroupRepository groupRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MemberBioSwitch bioSwitch;

    @Autowired
    private MemberIconSettings iconSettings;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            for (var screen : new String[]{"mobile", "desktop"}) {
                var user = userRepository.save(new User("browser-board-" + screen, passwordEncoder.encode(PASSWORD)));
                entityManager.persist(new UserProfile(user, "게시판" + screen));
                var voter = userRepository.save(new User("browser-voter-" + screen, passwordEncoder.encode(PASSWORD)));
                entityManager.persist(new UserProfile(voter, "추천인" + screen));
            }
        });
        var group = groupRepository.save(new BoardGroup("brw_group", "브라우저 그룹", 0, true));
        for (var code : new String[]{"brw_mobile", "brw_desktop", "brw_keep", "brw_dates", "brw_line_mobile", "brw_line_desktop", "brw_qna", "brw_market", "brw_jobs", "brw_find", "brw_photos", "brw_told", "brw_shown"}) {
            boardRepository.save(new Board(group, code,
                    new BoardSettings("브라우저 " + code.substring(4), null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true,
                            new BoardVoting(true, true, true), true)));
        }
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE code LIKE 'brw_line_%'", OneLineBoardSkin.ID);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE code = 'brw_qna'", QnaBoardSkin.ID);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE code = 'brw_market'", MarketBoardSkin.ID);
        jdbcTemplate.update("UPDATE boards SET skin = ? WHERE code = 'brw_jobs'", JobBoardSkin.ID);
        jdbcTemplate.update("UPDATE boards SET photo_filter = TRUE WHERE code IN ('brw_photos', 'brw_shown')");
        jdbcTemplate.update("UPDATE boards SET description = '서버와 저장장치, 조용한 컴퓨터 이야기를 나누는 곳입니다.' WHERE code IN ('brw_told', 'brw_shown')");
        for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                    AclSubjectType.LEVEL, "1"));
        }
        for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.REPLY, AclPermission.COMMENT}) {
            aclPolicyRepository.save(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), permission,
                    AclSubjectType.LEVEL, "2"));
        }
        // The voter of each screen manages that screen's 한줄 board (공지로 / 공지 해제 in a line). A board's own rules
        // replace its group's, so the board repeats them.
        for (var screen : new String[]{"mobile", "desktop"}) {
            var line = String.valueOf(boardRepository.findByCode("brw_line_" + screen).orElseThrow().getId());
            var voter = userRepository.findByUsername("browser-voter-" + screen).orElseThrow();
            for (var permission : new AclPermission[]{AclPermission.LIST, AclPermission.READ}) {
                aclPolicyRepository.save(AclPolicy.allow("BOARD", line, permission, AclSubjectType.LEVEL, "1"));
            }
            for (var permission : new AclPermission[]{AclPermission.WRITE, AclPermission.REPLY, AclPermission.COMMENT}) {
                aclPolicyRepository.save(AclPolicy.allow("BOARD", line, permission, AclSubjectType.LEVEL, "2"));
            }
            aclPolicyRepository.save(AclPolicy.allow("BOARD", line, AclPermission.MANAGE, AclSubjectType.USER,
                    String.valueOf(voter.getId())));
        }
    }

    /** A fresh browser on the screen size, signed in as the member and on the home page. */
    private void signIn(String screen, String username) {
        visit(screen);
        signInAs(username, PASSWORD);
    }

    /** A fresh browser on the screen size, not signed in. */
    private void visit(String screen) {
        if (context != null) {
            context.close();
        }
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
    }

    /** User decision 2026-12-30: a visitor's 글쓰기 stands where a member's does, and leads to signing in and on to the form. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aVisitorSignsInAndGoesOnToWriting(String screen) {
        visit(screen);
        page.navigate("/boards/brw_keep");
        var write = page.locator(screen.equals("mobile") ? ".top-tool[aria-label='글쓰기']" : ".write-link:visible");
        assertThat(write).hasCount(1);
        expectNoSidewaysScroll(screen + "-board-visitor");
        screenshot(screen + "-board-visitor");
        write.click();
        page.waitForURL("**/login?next=**");
        page.locator("#username").fill("browser-board-" + screen);
        page.locator("#password").fill(PASSWORD);
        page.keyboard().press("Enter");
        page.waitForURL("**/boards/brw_keep/write");
        assertThat(page.locator("#article-body")).isVisible();
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberWritesRepliesAndDeletes(String screen) {
        signIn(screen, "browser-board-" + screen);

        // The home page has a widget per readable board, linking to it.
        page.locator("#content a[href='/boards/brw_" + screen + "']").first().click();
        page.waitForURL("**/boards/brw_" + screen);
        assertThat(page.locator("#board-title")).hasText("브라우저 " + screen);
        assertThat(page.locator(".board-list")).containsText("게시물이 없습니다.");
        expectNoSidewaysScroll(screen + "-board-empty");
        var listName = page.locator("#board-title").boundingBox();
        var listBox = page.locator(".board-list-paper").boundingBox();

        page.locator(screen.equals("mobile") ? ".top-tool[aria-label='글쓰기']" : ".write-link:visible").click();
        page.locator("#title").fill("브라우저에서 쓴 글");
        page.locator("#article-body").fill("첫 줄\n둘째 줄");
        screenshot(screen + "-board-write");
        expectNoSidewaysScroll(screen + "-board-write");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_" + screen + "/*");
        assertThat(page.locator("#article-title")).containsText("브라우저에서 쓴 글");
        assertThat(page.locator(".article-content")).hasText("첫 줄\n둘째 줄");
        // The board's name and the box under it stay where they are on the list page, and the title lines up with the name.
        // (A phone hides the name: the row of boards above shows it. The list's head stands above its box there.)
        if (screen.equals("desktop")) {
            var postName = page.locator(".board-name-link").boundingBox();
            assertThat(postName.x).as("the board's name, across").isCloseTo(listName.x, within(0.5));
            assertThat(postName.y).as("the board's name, down").isCloseTo(listName.y, within(0.5));
            assertThat(page.locator("main article").first().boundingBox().y).as("the box").isCloseTo(listBox.y, within(0.5));
            assertThat(page.locator("#article-title").boundingBox().x).as("the title").isCloseTo(postName.x, within(0.5));
        }

        openMore();
        page.locator(".reply-link").click();
        page.locator("#article-body").fill("답글 내용");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_" + screen + "/*");
        assertThat(page.locator("#article-title")).containsText("답글");
        screenshot(screen + "-board-view");
        openMore();
        // 삭제 is the first of the buttons on the right beside the next one; on a phone too, all of them icons.
        var delete = page.locator(".delete-button").boundingBox();
        var reply = page.locator(".reply-link").boundingBox();
        assertThat(reply.y).as("삭제 on the line of the others").isCloseTo(delete.y, within(1.0));
        if (screen.equals("mobile")) {
            assertThat(reply.x).as("삭제 before the others").isGreaterThanOrEqualTo(delete.x + delete.width - 1);
        } else {
            assertThat(reply.x - (delete.x + delete.width)).as("the gap after 삭제").isBetween(4.0, 12.0);
        }
        // Under the comments only "목록" is left, without a box around it, its right edge in line with the buttons above.
        var last = page.locator("#content > :last-child");
        assertThat(last.locator("a")).hasText("목록");
        assertThat(last).hasCSS("background-color", "rgba(0, 0, 0, 0)");
        assertThat(last).hasCSS("box-shadow", "none");
        page.locator("#comment-form-content").focus(); // A phone's box is one line without its button until then.
        var list = last.locator("a").boundingBox();
        var send = page.locator("#comment-form button[type=submit]").boundingBox();
        assertThat(list.x + list.width).as("the right edge").isCloseTo(send.x + send.width, within(1.0));
        expectNoSidewaysScroll(screen + "-board-view");

        // Comments: write one, open its reply form with "답글", answer it, then delete the answer after the prompt.
        page.locator("#comment-form-content").fill("브라우저 댓글");
        var count = page.locator(".char-count[data-char-count-for=comment-form-content]");
        assertThat(count).hasText("7 / 2,000");
        assertThat(count).hasClass(java.util.regex.Pattern.compile("text-faint"));
        page.locator("#comment-form button[type=submit]").click();
        page.waitForURL(url -> url.contains("?c="));
        var comment = page.locator(".comment").first();
        assertThat(comment.locator(".comment-content")).hasText("브라우저 댓글");
        var replyButton = comment.locator(".comment-reply-button");
        var replyForm = comment.locator("form[id^='reply-form-']");
        // The form is made when "답글" is pressed; pressed again it closes and keeps what was typed.
        assertThat(replyForm).hasCount(0);
        assertThat(replyButton).hasAttribute("aria-expanded", "false");
        replyButton.click();
        assertThat(replyForm).isVisible();
        assertThat(replyButton).hasAttribute("aria-expanded", "true");
        assertThat(replyForm.locator("textarea")).isFocused();
        assertThat(replyForm.locator("textarea")).hasValue("");
        replyForm.locator("textarea").fill("브라우저 답글");
        assertThat(replyForm.locator(".char-count")).hasText("7 / 2,000");
        replyButton.click();
        assertThat(replyForm).isHidden();
        replyButton.click();
        assertThat(replyForm).hasCount(1);
        assertThat(replyForm.locator("textarea")).hasValue("브라우저 답글");
        replyForm.locator("button[type=submit]").click();
        assertThat(page.locator(".comment-reply .comment-content")).hasText("브라우저 답글");
        assertThat(page.locator(".comment-count")).hasText("2");
        screenshot(screen + "-board-comments");
        expectNoSidewaysScroll(screen + "-board-comments");
        // An answer to the reply starts with whom it answers.
        page.locator(".comment-reply .comment-reply-button").click();
        assertThat(page.locator(".comment-reply form[id^='reply-form-'] textarea"))
                .hasValue(java.util.regex.Pattern.compile("^@.+ $"));
        openMore(page.locator(".comment-reply"));
        page.locator(".comment-reply .comment-delete-button").click();
        agree();
        assertThat(page.locator(".comment-reply")).hasCount(0);
        assertThat(page.locator(".comment-count")).hasText("1");

        // The reply sits right under its post, marked as a reply.
        page.navigate("/boards/brw_" + screen);
        var rows = page.locator(".article-row");
        assertThat(rows).hasCount(2);
        assertThat(rows.nth(0)).containsText("브라우저에서 쓴 글");
        assertThat(rows.nth(1).locator(".reply-mark")).isVisible();
        screenshot(screen + "-board-list");
        expectNoSidewaysScroll(screen + "-board-list");

        // Deleting asks first and lands back on the list.
        rows.nth(1).locator("a").click();
        openMore();
        page.locator(".delete-button").click();
        agree();
        page.waitForURL("**/boards/brw_" + screen + "?deleted");
        assertThat(page.locator(".board-notice")).hasText("글을 삭제했습니다.");
        assertThat(page.locator(".article-row")).hasCount(1);

        // The author cannot vote on their own post; another member recommends it, then turns it into a not-recommend.
        page.locator(".article-row a").click();
        assertThat(page.locator("article > header .vote-up-count")).hasText("0");
        assertThat(page.locator("#votes")).hasCount(0);
        screenshot(screen + "-board-own-post");
        expectNoSidewaysScroll(screen + "-board-own-post");
        signIn(screen, "browser-voter-" + screen);
        page.navigate("/boards/brw_" + screen);
        page.locator(".article-row a").click();
        page.locator("#votes .vote-up").click();
        // Without loading the page again: the outcome is a toast by the button.
        assertThat(page.locator(".site-toast")).hasText("추천했습니다.");
        // The count is under the title, the button only the word (user decision 2026-12-31).
        assertThat(page.locator("article > header .vote-up-count")).hasText("1");
        assertThat(page.locator("#votes .vote-up")).hasText("추천 취소");
        // A given vote too looks like 목록: no picture, color or bold of its own (user decision 2026-12-31).
        assertThat(page.locator("#votes svg")).hasCount(0);
        page.mouse().move(0, 0);
        var word = screen.equals("mobile") ? " .word-box" : "";
        var listButton = page.locator(".post-actions > div:last-of-type .list-button" + word);
        for (var vote : List.of(".vote-up", ".vote-down")) {
            for (var look : List.of("color", "font-weight", "font-size", "background-color", "border-top-color", "border-top-width", "border-top-left-radius")) {
                assertThat(page.locator("#votes " + vote + word)).hasCSS(look, (String) listButton.evaluate("(at, look) => getComputedStyle(at)[look]", look));
            }
        }
        assertThat(page.locator("#votes .vote-up").boundingBox().height).as("as high as 비추천")
                .isCloseTo(page.locator("#votes .vote-down").boundingBox().height, within(0.5));
        var others = page.locator(".post-actions > div:last-of-type :is(a, button):visible");
        var up = page.locator("#votes .vote-up").boundingBox();
        var next = others.first().boundingBox();
        assertThat(up.y + up.height / 2).as("on the line of the other buttons").isCloseTo(next.y + next.height / 2, within(1.0));
        assertThat(up.height).as("as high as the others").isCloseTo(next.height, within(0.5));
        assertThat(up.x).isLessThan(next.x);
        if (!screen.equals("mobile")) { // Right before the others at the right end.
            var down = page.locator("#votes .vote-down").boundingBox();
            assertThat(next.x - down.x - down.width).as("the gap after 비추천").isCloseTo(down.x - up.x - up.width, within(1.0));
        }
        screenshot(screen + "-board-votes");
        expectNoSidewaysScroll(screen + "-board-votes");
        page.locator("#votes .vote-down").click();
        assertThat(page.locator(".site-toast")).hasText("추천을 비추천으로 바꿨습니다.");
        assertThat(page.locator("#votes .vote-down")).hasText("비추천 취소");
        assertThat(page.locator("#votes .vote-up")).hasText("추천");
        assertThat(page.locator("article > header .vote-up-count")).hasText("0");
        assertThat(page.locator("article > header .vote-down-count")).hasText("1");
        // The same member reports the post with a reason and a note, and cannot report it twice.
        openMore();
        page.locator("main a.report-link").click();
        page.waitForURL("**/report");
        page.locator("label:has-text('스팸·광고') input[type=radio]").check();
        page.locator("#report-detail").fill("광고 글입니다");
        screenshot(screen + "-board-report");
        expectNoSidewaysScroll(screen + "-board-report");
        page.locator("main form button[type=submit]").click();
        assertThat(page.locator(".report-message")).hasText("신고했습니다. 관리자가 확인합니다.");
        openMore();
        page.locator("main a.report-link").click();
        assertThat(page.locator("#report-done")).containsText("이미 신고한 게시글입니다.");

        // With scraps allowed the voter keeps the post, finds it on the my page and deletes it there.
        jdbcTemplate.update("UPDATE boards SET use_scrap = true WHERE code = ?", "brw_" + screen);
        page.navigate("/boards/brw_" + screen);
        page.locator(".article-row a").click();
        var scrap = page.locator(":is(.scrap-button, .scrap-top):visible");
        scrap.click();
        assertThat(scrap).hasText("스크랩 취소");
        expectNoSidewaysScroll(screen + "-board-scrap");
        page.navigate("/my/scraps");
        assertThat(page.locator(".activity-row")).hasCount(1);
        screenshot(screen + "-my-scraps");
        expectNoSidewaysScroll(screen + "-my-scraps");
        page.locator(".activity-row .scrap-delete").click();
        page.locator(".ask-box-yes").click();
        assertThat(page.locator(".activity-empty")).hasText("스크랩한 글이 없습니다.");

        page.navigate("/boards/brw_" + screen);
        assertThat(page.locator(".article-row .vote-down-count").first()).hasText("1");
        expectNoSidewaysScroll(screen + "-board-list-votes");

        // The voter comments; the author is told on signing in, opens the notification and lands on the comment.
        page.locator(".article-row a").click();
        page.locator("#comment-form-content").fill("알림 가는 댓글");
        page.locator("#comment-form button[type=submit]").click();
        page.waitForURL(url -> url.contains("?c="));
        signIn(screen, "browser-board-" + screen);
        var alert = page.locator("#login-alert");
        assertThat(alert).isVisible();
        assertThat(alert.locator(".login-alert-count")).hasText("1");
        screenshot(screen + "-login-alert");
        alert.locator(".login-alert-open").click();
        page.waitForURL("**/notifications");
        var item = page.locator(".notification").first();
        assertThat(item).containsText("님이 내 글에 댓글을 남겼습니다.");
        assertThat(item.locator(".notification-post")).hasText("글: 브라우저에서 쓴 글");
        assertThat(item).hasClass(java.util.regex.Pattern.compile("notification-unread"));
        screenshot(screen + "-notifications");
        expectNoSidewaysScroll(screen + "-notifications");
        // The name stands above the box, as a board's does; the counts are on the tabs, in one row with the buttons, hundreds on a narrow phone too.
        var name = page.locator("#notifications-title").boundingBox();
        var row = page.locator(".notification-head").boundingBox();
        assertThat(name.y + name.height).as("the name above the box").isLessThanOrEqualTo(row.y);
        assertThat(page.locator(".notification-filter-all")).hasText("전체 1");
        page.locator(".notification-total, .notification-filter-unread > span").evaluateAll("all => all.forEach(count => { count.textContent = '128'; })");
        assertThat(page.locator(".notification-head").boundingBox().height).as("still one row").isEqualTo(row.height);
        // One is deleted with the trash can, all of them with words; both are large enough for a finger and end at the same line.
        var trash = item.locator(".notification-delete");
        assertThat(trash.locator("svg")).isVisible();
        assertThat(trash).hasText("");
        var one = trash.boundingBox();
        var all = page.locator(".delete-all-button").boundingBox();
        assertThat(Math.min(one.width, one.height)).as("the trash can's size").isGreaterThanOrEqualTo(40);
        assertThat(all.height).as("the words' height").isGreaterThanOrEqualTo(40);
        var icon = trash.locator("svg").boundingBox();
        double words = ((Number) page.locator(".delete-all-button").evaluate(
                "button => { const range = document.createRange(); range.selectNodeContents(button); return range.getBoundingClientRect().right; }")).doubleValue();
        assertThat(icon.x + icon.width).as("one right edge").isCloseTo(words, org.assertj.core.data.Offset.offset(3.0));
        item.locator(".notification-open").click();
        page.waitForURL(url -> url.contains("?c="));
        assertThat(page.locator(".notification-badge").first()).isHidden();
        page.navigate("/notifications");
        page.locator(".delete-all-button").click();
        agree();
        page.waitForURL("**/notifications?cleared");
        assertThat(page.locator(".notification-list")).containsText("알림이 없습니다.");
        assertThat(page.locator(".notification-head")).hasCount(0);
    }

    /**
     * Deleting asks in a small box by the pressed button, not in the browser's own window at the top: under it, or above
     * it at the bottom of the window, within the width. Escape, 취소, the button again and a press elsewhere delete
     * nothing; Tab goes between its two buttons, and Enter answers 확인.
     */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void deletingAsksInABoxByTheButton(String screen) {
        signIn(screen, "browser-voter-" + screen);
        page.navigate("/boards/brw_keep/write");
        page.locator("#title").fill("상자로 묻는 글 " + screen);
        page.locator("#article-body").fill("지우기 전에 묻습니다.\n" + "긴 글\n".repeat(40));
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(java.util.regex.Pattern.compile(".*/boards/brw_keep/[0-9]+.*"));
        var address = page.url();
        var windows = new ArrayList<String>();
        page.onDialog(dialog -> windows.add(dialog.message()));
        openMore();
        var button = page.locator(".delete-button");
        var box = page.locator(".ask-box");

        button.evaluate("b => window.scrollBy(0, b.getBoundingClientRect().top - 200)");
        button.click();
        assertThat(box).containsText("이 글을 삭제할까요? 되돌릴 수 없습니다.");
        var at = button.boundingBox();
        assertThat(box.boundingBox().y).as("under the button").isBetween(at.y + at.height, at.y + at.height + 16);
        screenshot(screen + "-confirm-box");
        expectNoSidewaysScroll(screen + "-confirm-box");
        assertThat(page.locator(".ask-box-yes")).isFocused();
        page.keyboard().press("Tab");
        assertThat(page.locator(".ask-box-no")).isFocused();
        page.keyboard().press("Escape");
        assertThat(box).hasCount(0);
        assertThat(button).isFocused();
        button.click();
        page.locator(".ask-box-no").click();
        assertThat(box).hasCount(0);
        button.click();
        assertThat(box).isVisible();
        page.mouse().click(at.x + 5, at.y + 5);
        assertThat(box).hasCount(0);
        button.click();
        page.mouse().click(5, 5);
        assertThat(box).hasCount(0);

        // At the foot of the window, on a phone over the bar there.
        button.evaluate("b => window.scrollBy(0, b.getBoundingClientRect().bottom - innerHeight + 10"
                + " + document.getElementById('phone-bar').offsetHeight)");
        button.click();
        at = button.boundingBox();
        assertThat(box.boundingBox().y + box.boundingBox().height).as("above the button").isBetween(at.y - 16, at.y);
        page.keyboard().press("Escape");
        assertThat(page.url()).as("nothing sent so far").isEqualTo(address);

        button.focus();
        page.keyboard().press("Enter");
        page.keyboard().press("Enter");
        page.waitForURL("**/boards/brw_keep?deleted");
        assertThat(windows).as("the browser's own windows").isEmpty();
    }

    /** A board's name is a link to its list's first page everywhere; on the post form it asks before losing what was written. */
    @Test
    void theBoardsNameLeadsToTheFirstPageOfItsList() {
        signIn("desktop", "browser-board-desktop");
        page.navigate("/boards/brw_keep?field=TITLE&q=%EC%97%86%EB%8A%94%EA%B8%80&page=2");
        page.locator("#board-title a").click();
        page.waitForURL(url -> url.endsWith("/boards/brw_keep"));

        page.navigate("/boards/brw_keep/write");
        page.locator("#title").fill("쓰다 만 글");
        var asked = new ArrayList<String>();
        page.onDialog(dialog -> asked.add(dialog.type()));
        page.locator("main > a.board-name-link[href='/boards/brw_keep']").click();
        page.waitForURL(url -> url.endsWith("/boards/brw_keep"));
        assertThat(asked).containsExactly("beforeunload");
    }

    /**
     * A post sent after the sign-in ran out does not go up, and is not lost: the login page says the sign-in ran out,
     * the home page after signing in links back to the form, which gets the title and text again; once the post is
     * up the copy is gone.
     */
    @Test
    void aPostSentAfterTheSignInRanOutComesBackToTheForm() {
        signIn("desktop", "browser-board-desktop");
        page.navigate("/boards/brw_keep/write");
        page.locator("#title").fill("세션이 끊긴 글");
        page.locator("#article-body").fill("오래 쓴 본문\n둘째 줄");
        context.clearCookies();
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/login?expired");
        assertThat(page.locator(".login-notice")).hasText("로그인이 만료되었습니다. 다시 로그인하세요.");
        assertThat(page.locator(".post-unsent")).hasCount(0);
        page.locator("#username").fill("browser-board-desktop");
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
        var unsent = page.locator(".post-unsent");
        assertThat(unsent).isVisible();
        screenshot("desktop-post-unsent");

        unsent.locator("a").click();
        page.waitForURL("**/boards/brw_keep/write");
        assertThat(page.locator(".post-restored")).isVisible();
        assertThat(page.locator("#title")).hasValue("세션이 끊긴 글");
        assertThat(page.locator("#article-body")).hasValue("오래 쓴 본문\n둘째 줄");
        screenshot("desktop-post-restored");

        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_keep/*");
        assertThat(page.locator("#article-title")).containsText("세션이 끊긴 글");
        page.navigate("/boards/brw_keep/write");
        assertThat(page.locator("#title")).hasValue("");
        assertThat(page.locator(".post-restored")).hasCount(0);
        page.navigate("/");
        assertThat(page.locator(".post-unsent")).hasCount(0);
    }

    /**
     * 자기소개·서명: a member writes a public profile and a signature on the member page (the count follows the typing);
     * the signature shows under their post, the profile only when "프로필 보기" in their name's menu opens it in a dialog
     * with the address as a link.
     */
    @Test
    void aPublicProfileShowsUnderThePostAndInThePopup() {
        // Profiles are off until an administrator switches them on.
        for (var key : List.of(MemberBioSwitch.KEY, MemberBioSwitch.SIGNATURE_KEY)) {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", key);
            settingCache.onSaved(new SiteSettingChangedEvent(key));
        }
        try {
            profileJourney();
        } finally {
            for (var key : List.of(MemberBioSwitch.KEY, MemberBioSwitch.SIGNATURE_KEY)) {
                jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = ?", key);
                settingCache.onSaved(new SiteSettingChangedEvent(key));
            }
        }
    }

    private void profileJourney() {
        signIn("mobile", "browser-voter-mobile");
        page.navigate("/my/profile?edit=bio");
        page.locator("#bio-content").fill("브라우저 소개입니다. https://example.com/bio");
        assertThat(page.locator("[data-char-count-for=bio-content] .char-count-value")).hasText("35");
        page.locator("#bio-open").check();
        page.locator("#save-bio").click();
        page.waitForURL("**/my/profile?saved");
        assertThat(page.locator("#row-bio .my-fact-now")).hasText("브라우저 소개입니다. https://example.com/bio");
        page.navigate("/my/profile?edit=signature");
        page.locator("#signature-text").fill("브라우저 서명 https://example.com/sig");
        page.locator("#save-signature").click();
        page.waitForURL("**/my/profile?saved");
        page.navigate("/boards/brw_keep/write");
        page.locator("#title").fill("프로필 있는 글");
        page.locator("#article-body").fill("본문");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_keep/*");
        var postUrl = page.url();

        signIn("mobile", "browser-board-mobile");
        page.navigate(postUrl);
        assertThat(page.locator("#author-signature")).containsText("브라우저 서명");
        assertThat(page.locator("#author-signature a")).hasAttribute("href", "https://example.com/sig");
        assertThat(page.locator("main")).not().containsText("브라우저 소개입니다.");
        page.locator("main dd .member-name").first().click();
        page.locator(".member-menu a", new Page.LocatorOptions().setHasText("프로필 보기")).click();
        var dialog = page.locator("dialog.member-profile");
        assertThat(dialog).isVisible();
        assertThat(dialog.locator("h2")).hasText("추천인mobile 프로필");
        assertThat(dialog.locator(".member-profile-text a")).hasAttribute("href", "https://example.com/bio");
        assertThat(dialog.locator(".member-profile-text")).hasText("브라우저 소개입니다. https://example.com/bio");
        expectNoSidewaysScroll("mobile-member-profile");
        screenshot("mobile-member-profile");
        dialog.locator("button").click();
        assertThat(page.locator("dialog.member-profile")).hasCount(0);
    }

    /**
     * 닉네임 아이콘: a member uploads an icon on the member page; their post then shows it instead of the nickname, and
     * clicking it still opens the member menu.
     */
    @Test
    void aNicknameIconIsShownInsteadOfTheNickname() throws Exception {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", MemberIconSettings.ENABLED_KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(MemberIconSettings.ENABLED_KEY));
        try {
            signIn("desktop", "browser-voter-desktop");
            page.navigate("/my/profile?edit=icon");
            assertThat(page.locator("#icon-file")).isFocused();
            var save = page.locator("#save-icon");
            var change = page.locator("#row-icon .my-icon-choose");
            assertThat(save).isHidden();
            assertThat(page.locator("#remove-icon")).hasCount(0);
            page.locator("#icon-file").setInputFiles(new com.microsoft.playwright.options.FilePayload("large.png", "image/png",
                    new byte[20 * 1024 * 1024 + 1]));
            org.assertj.core.api.Assertions.assertThat(page.locator("#icon-file").evaluate("box => box.validationMessage"))
                    .isEqualTo("그림 파일은 20MB까지 올릴 수 있습니다.");
            assertThat(save).isHidden();
            // A press on 변경 opens the browser's window for a file; what was chosen shows before it is saved.
            var icon120 = new com.microsoft.playwright.options.FilePayload("icon.png", "image/png", TestPictures.png(120, 30));
            page.waitForFileChooser(change::click).setFiles(icon120);
            assertThat(page.locator("#row-icon .my-face img")).hasAttribute("src", Pattern.compile("^data:image/png"));
            assertThat(change).isHidden();
            assertThat(page.locator("#icon-hint")).hasText("옆으로 긴 그림(4:1)이 잘 어울립니다.");
            assertThat(page.locator("#icon-hint")).hasCSS("font-size", "12px");
            page.locator("#cancel-icon").click();
            assertThat(page.locator("#row-icon .my-face-letter")).isVisible();
            assertThat(page.locator("#icon-hint")).isHidden();
            assertThat(page.locator("#icon-file")).isFocused();
            page.locator("#icon-file").setInputFiles(icon120);
            assertThat(save).isFocused();
            save.click();
            page.waitForURL("**/my/profile?saved");
            assertThat(page.locator("#row-icon .my-face img")).isVisible();
            openProfileCard(page);
            assertThat(page.locator("#profile-card .profile-icon")).isVisible();
            // Its words stand in one line at the end of the row, under each other with the ones of the other rows, before and
            // after a file is chosen, and never over the picture or the note.
            for (int width : new int[]{1265, 390, 320}) {
                page.setViewportSize(width, 700);
                page.navigate("/my/profile");
                for (var words : List.of("#remove-icon, .my-icon-choose", "#save-icon, #cancel-icon")) {
                    org.assertj.core.api.Assertions.assertThat((String) page.evaluate("""
                            words => {
                                const box = part => (part.nodeType ? part : document.querySelector(part)).getBoundingClientRect();
                                const [first, last] = [...document.querySelectorAll('#row-icon :is(' + words + ')')].map(box);
                                const middle = place => (place.top + place.bottom) / 2;
                                const hint = box('#icon-hint');
                                return [box('#row-icon .my-face').right <= first.left, first.right < last.left,
                                    Math.abs(middle(first) - middle(last)) < 1,
                                    Math.abs(last.right - box('#row-nickname .my-fact-word').right) < 1,
                                    hint.height === 0 || hint.top >= Math.max(first.bottom, box('#row-icon .my-face').bottom)].join(' ');
                            }""", words)).as(width + " px: " + words).isEqualTo("true true true true true");
                    page.locator("#icon-file").setInputFiles(icon120);
                }
                expectNoSidewaysScroll("my-icon-row-" + width);
                screenshot("my-icon-row-" + width);
            }
            page.setViewportSize(1265, 700);
            // The picture on the card leads there from any page.
            page.navigate("/my/points");
            openProfileCard(page);
            page.locator("#profile-card .profile-icon").click();
            page.waitForURL("**/my/profile?edit=icon");
            assertThat(page.locator("#icon-file")).isFocused();
            // Taking it away asks once.
            page.locator("#remove-icon").click();
            assertThat(page.locator(".ask-box")).containsText("아이콘을 지울까요?");
            page.navigate("/boards/brw_keep/write");
            page.locator("#title").fill("아이콘 있는 글");
            page.locator("#article-body").fill("본문");
            page.locator("main form[method=post] button[type=submit]").click();
            page.waitForURL("**/boards/brw_keep/*");
            var postUrl = page.url();

            signIn("desktop", "browser-board-desktop");
            page.navigate(postUrl);
            var icon = page.locator("main dd .member-name img.member-icon");
            assertThat(icon).isVisible();
            assertThat(icon).hasAttribute("alt", "추천인desktop");
            org.assertj.core.api.Assertions.assertThat(icon.boundingBox().height).as("a wide picture is 70% of it, as high as the 12px date").isEqualTo(17.0);
            org.assertj.core.api.Assertions.assertThat(icon.boundingBox().width).isCloseTo(47.6, within(0.5));
            assertThat(icon).hasCSS("opacity", "0.6");
            // On one line with the date and the views, also with the name beside it, as where members trade.
            org.assertj.core.api.Assertions.assertThat((String) page.evaluate("""
                    () => {
                        const icon = document.querySelector('main dd .member-name img.member-icon');
                        const views = document.querySelector('.article-views');
                        const middle = at => { const box = at.getBoundingClientRect(); return (box.top + box.bottom) / 2; };
                        const alone = middle(icon) - middle(views);
                        const nick = document.createElement('span');
                        nick.className = 'member-nick inline-block max-w-[12rem] truncate align-bottom';
                        nick.textContent = '0';
                        icon.after(nick);
                        const beside = middle(nick) - middle(views);
                        nick.remove();
                        return Math.abs(alone) < 1 && Math.abs(beside) < 0.6 ? 'ok' : alone + ' ' + beside;
                    }""")).isEqualTo("ok");
            screenshot("desktop-member-icon");
            icon.click();
            assertThat(page.locator(".member-menu")).isVisible();
            assertThat(page.locator(".member-menu-who")).hasText(Pattern.compile("^추천인desktop\\s*Lv 2$"));
            screenshot("desktop-member-icon-menu");
            // In the board's list too: as high as the letters beside it, on one line with the date.
            for (int width : new int[]{1265, 390}) {
                page.setViewportSize(width, 700);
                page.navigate("/boards/brw_keep");
                org.assertj.core.api.Assertions.assertThat((String) page.evaluate("""
                        () => {
                            const row = [...document.querySelectorAll('.article-row')].find(one => one.textContent.includes('아이콘 있는 글'));
                            const icon = row.querySelector('.row-facts img.member-icon');
                            const middle = box => (box.top + box.bottom) / 2;
                            const words = document.createTreeWalker(row, NodeFilter.SHOW_TEXT);
                            const range = document.createRange();
                            while (words.nextNode()) {
                                if (words.currentNode.parentElement.offsetParent && /^\\s*\\d\\d:\\d\\d\\s*$/.test(words.currentNode.data))
                                    range.selectNodeContents(words.currentNode);
                            }
                            const off = middle(icon.getBoundingClientRect()) - middle(range.getBoundingClientRect());
                            return icon.getBoundingClientRect().height + (Math.abs(off) < 1.1 ? ' ok' : ' off by ' + off);
                        }""")).as(width + " px").isEqualTo((width > 767 ? 17 : 16) + " ok");
            }
            page.setViewportSize(1265, 700);
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = ?", MemberIconSettings.ENABLED_KEY);
            settingCache.onSaved(new SiteSettingChangedEvent(MemberIconSettings.ENABLED_KEY));
        }
    }

    /** A withdrawn member's post keeps their nickname; clicking it says only that they have withdrawn. */
    @Test
    void aWithdrawnMembersNameSaysTheyHaveWithdrawn() {
        transactionTemplate.executeWithoutResult(status -> {
            var user = userRepository.save(new User("browser-leaver", passwordEncoder.encode(PASSWORD)));
            entityManager.persist(new UserProfile(user, "떠난이-화면"));
        });
        signIn("desktop", "browser-leaver");
        page.navigate("/boards/brw_keep/write");
        page.locator("#title").fill("떠난 사람의 글");
        page.locator("#article-body").fill("본문");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_keep/*");
        var postUrl = page.url();
        jdbcTemplate.update("UPDATE users SET status = 'WITHDRAWN' WHERE username = 'browser-leaver'");

        signIn("desktop", "browser-board-desktop");
        page.navigate(postUrl);
        var name = page.locator("main dd .member-name");
        assertThat(name).hasText("떠난이-화면");
        name.click();
        var menu = page.locator(".member-menu");
        assertThat(menu).hasText("탈퇴한 회원입니다");
        assertThat(menu.locator("a")).hasCount(0);
        screenshot("desktop-withdrawn-member-menu");
    }

    /**
     * The member menu opens and closes by mouse and by keyboard: Enter or Space on the name opens it with the first
     * item focused, Escape closes it and puts the focus back on the name; a second click on the name, a click
     * elsewhere or following an item closes it.
     */
    @Test
    void theMemberMenuOpensAndClosesByMouseAndKeyboard() {
        signIn("desktop", "browser-voter-desktop");
        page.navigate("/boards/brw_keep/write");
        page.locator("#title").fill("메뉴를 열어 볼 글");
        page.locator("#article-body").fill("본문");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_keep/*");
        var postUrl = page.url();

        signIn("desktop", "browser-board-desktop");
        page.navigate(postUrl);
        var name = page.locator("main dd .member-name");
        var menu = page.locator(".member-menu");
        assertThat(name).hasAttribute("aria-expanded", "false");

        name.click();
        assertThat(menu).isVisible();
        assertThat(name).hasAttribute("aria-expanded", "true");
        assertThat(menu.locator("[role=menuitem]").first()).isFocused();
        name.click();
        assertThat(menu).hasCount(0);
        assertThat(name).hasAttribute("aria-expanded", "false");

        name.click();
        page.locator("#article-title").click();
        assertThat(menu).hasCount(0);

        name.focus();
        page.keyboard().press("Enter");
        assertThat(menu).isVisible();
        assertThat(menu.locator("[role=menuitem]").first()).isFocused();
        screenshot("desktop-member-menu-keyboard");
        page.keyboard().press("Escape");
        assertThat(menu).hasCount(0);
        assertThat(name).isFocused();
        assertThat(name).hasAttribute("aria-expanded", "false");

        page.keyboard().press(" ");
        assertThat(menu).isVisible();
        page.keyboard().press("Escape");
        assertThat(menu).hasCount(0);

        name.click();
        page.locator(".member-menu a", new Page.LocatorOptions().setHasText("작성글 보기")).click();
        page.waitForURL("**/boards/brw_keep?field=AUTHOR**");
        assertThat(page.locator(".member-menu")).hasCount(0);
    }

    /**
     * The date of a post from an earlier year ("2025-08-28") stays on one line in the list on a tablet and a desktop,
     * also in a font with wide digits (letter spacing stands in for it: the fonts here differ from a Mac's or iPad's).
     */
    @ParameterizedTest
    @ValueSource(ints = {768, 820, 1024, 1280})
    void aDateWithItsYearStaysOnOneLineInTheList(int width) {
        signIn("desktop", "browser-voter-desktop");
        page.navigate("/boards/brw_dates/write");
        page.locator("#title").fill("지난해 글의 날짜");
        page.locator("#article-body").fill("본문");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_dates/*");

        page.setViewportSize(width, 900);
        page.navigate("/boards/brw_dates");
        var date = page.locator(".article-row a > span:nth-child(4)").first();
        assertThat(date).isVisible();
        var lineHeight = date.boundingBox().height;
        date.evaluate("e => { e.textContent = '2025-08-28'; e.style.letterSpacing = '0.1em'; }");
        org.assertj.core.api.Assertions.assertThat(date.boundingBox().height).isEqualTo(lineHeight);
        expectNoSidewaysScroll("board-dates-" + width);
    }

    /** User decision 2026-12-27: on a wide screen the number, date and views are small and in one faint tone, title and author are not. */
    @Test
    void theNumberDateAndViewsAreSmallAndFaintInTheList() {
        signIn("desktop", "browser-voter-desktop");
        page.navigate("/boards/brw_dates/write");
        page.locator("#title").fill("작고 흐린 칸을 보는 글");
        page.locator("#article-body").fill("본문");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_dates/*");
        page.setViewportSize(1280, 900);
        for (var list : List.of("/boards/brw_dates", "/recent")) {
            page.navigate(list);
            var parts = page.locator(".article-row a", new Page.LocatorOptions().setHasText("작고 흐린 칸을 보는 글")).first().locator("> span");
            var look = "part => { const css = getComputedStyle(part); return css.fontSize + ' ' + css.color; }";
            var date = parts.nth(3).evaluate(look);
            assertThat(parts.nth(3)).hasCSS("font-size", "12px");
            org.assertj.core.api.Assertions.assertThat(parts.nth(4).evaluate(look)).as("views, " + list).isEqualTo(date);
            if (!list.equals("/recent")) {
                org.assertj.core.api.Assertions.assertThat(parts.nth(0).evaluate(look)).as("number").isEqualTo(date);
            }
            assertThat(parts.nth(1)).hasCSS("font-size", "14px");
            assertThat(parts.nth(2)).hasCSS("font-size", "14px");
        }
    }

    /**
     * What a search found stands where the description and the count do, so the list stays in its place, with a long word (cut
     * short), with a long description and beside "사진 글만" too; the line never runs into the buttons beside it. On a phone
     * the opened search is a part of the page and pushes the list down (user decision 2026-12-28).
     */
    @ParameterizedTest
    @ValueSource(strings = {"brw_find", "brw_photos", "brw_told", "brw_shown"})
    void aSearchLeavesTheListInItsPlace(String board) {
        signIn("desktop", "browser-voter-desktop");
        var words = "저장장치와 메모리를 바꿀때 살펴볼점이 무엇인지 알려주세요";
        page.navigate("/boards/" + board + "/write");
        page.locator("#title").fill(words);
        page.locator("#article-body").fill("본문입니다");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/" + board + "/*");

        for (int width : new int[]{360, 390, 1280}) {
            boolean phone = width < 768;
            page.setViewportSize(width, 900);
            page.navigate("/boards/" + board);
            if (!phone) {
                assertThat(page.locator(".board-total")).hasText("전체 글 1");
            }
            var place = page.locator(".article-row").first().boundingBox().y;
            for (var query : new String[]{"메모리를", words}) {
                page.navigate("/boards/" + board);
                assertThat(page.locator("#search-fold")).isHidden();
                page.locator(phone ? ".top-search" : ".search-open").click();
                assertThat(page.locator("#search-query")).isFocused();
                var opened = board + " " + width + " opened";
                var row = page.locator(".article-row").first().boundingBox();
                if (phone) {
                    var search = page.locator("#search-fold").boundingBox();
                    assertThat(row.y).as(opened).isGreaterThanOrEqualTo(search.y + search.height);
                } else {
                    assertThat(row.y).as(opened).isCloseTo(place, within(0.5));
                }
                expectNoSidewaysScroll(board + "-search-opened-" + width);
                page.locator("#search-query").fill(query);
                page.keyboard().press("Enter");
                var found = page.locator(".board-list-box > header .search-result");
                assertThat(found).containsText("검색 결과 1");
                var name = board + " " + width + " " + query;
                if (!phone) {
                    assertThat(page.locator(".article-row").first().boundingBox().y).as(name).isCloseTo(place, within(0.5));
                }
                var link = found.locator("a").boundingBox();
                var count = found.locator("> span").first().boundingBox();
                assertThat(page.locator(".board-total:visible")).hasCount(0);
                double beside = phone ? width // A phone has it in a line of its own.
                        : page.locator(".board-list-box > header :is(.photo-filter, .search-open, .write-link):visible").first().boundingBox().x;
                assertThat(Math.max(link.x + link.width, count.x + count.width)).as(name).isLessThanOrEqualTo(beside);
                assertThat((boolean) found.evaluate("e => e.scrollWidth <= e.clientWidth")).as(name).isTrue();
                expectNoSidewaysScroll(board + "-search-" + width);
            }
            page.locator(phone ? ".top-search" : ".search-open").click();
            assertThat(page.locator("#search-query")).hasValue(words);
            page.keyboard().press("Escape");
            assertThat(page.locator("#search-fold")).isHidden();
            var box = page.locator(".board-list-paper").boundingBox();
            var last = page.locator(".article-row").last().boundingBox();
            assertThat(box.y + box.height).as("nothing under a list of one page but a phone's 6px").isCloseTo(last.y + last.height, within(7.0));
            page.locator(".search-result a").click();
            page.waitForURL(url -> url.endsWith("/boards/" + board));
        }
    }

    /**
     * 한줄 게시판: a line is written in the box above the list, "수정" opens its form in the line (focused), "취소" closes
     * it, a saved change shows in place, and deleting asks first. Nothing scrolls sideways.
     */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aOneLinePostIsWrittenChangedAndDeletedInItsLine(String screen) {
        signIn(screen, "browser-board-" + screen);
        var list = "/boards/brw_line_" + screen;
        page.navigate(list);
        assertThat(page.locator(".write-link")).hasCount(0);
        page.locator("#line-form input[name=text]").fill("브라우저에서 쓴 한 줄");
        page.locator("#line-form button[type=submit]").click();
        page.waitForURL(url -> url.contains("#line-"));
        var row = page.locator(".line-row").first();
        assertThat(row.locator(".line-words")).hasText("브라우저에서 쓴 한 줄");
        // As in the other lists: the date is small, and on a phone no line stands between the rows.
        assertThat(row.locator(".line-meta")).hasCSS("font-size", "12px");
        org.assertj.core.api.Assertions.assertThat(page.locator(".line-list").evaluate("""
                list => getComputedStyle(list.appendChild(list.firstElementChild.cloneNode(true))).borderTopWidth"""))
                .isEqualTo(screen.equals("mobile") ? "0px" : "1px");
        page.reload();

        var edit = row.locator("form.line-edit");
        assertThat(edit).isHidden();
        row.locator(".line-edit-button").click();
        assertThat(edit).isVisible();
        assertThat(edit.locator("input[name=text]")).isFocused();
        screenshot(screen + "-oneline-edit");
        expectNoSidewaysScroll(screen + "-oneline-edit");
        edit.locator("button[type=button]").click();
        assertThat(edit).isHidden();

        row.locator(".line-edit-button").click();
        edit.locator("input[name=text]").fill("고친 한 줄");
        edit.locator("button[type=submit]").click();
        page.waitForURL(url -> url.contains("#line-"));
        assertThat(page.locator(".line-row").first().locator(".line-words")).hasText("고친 한 줄");
        screenshot(screen + "-oneline-list");
        expectNoSidewaysScroll(screen + "-oneline-list");

        page.locator(".line-row").first().locator(".line-delete-button").click();
        agree();
        assertThat(page.locator(".line-row")).hasCount(0);
        assertThat(page.locator(".site-toast")).hasText("글을 삭제했습니다.");
    }

    /** 한줄 게시판: a board manager makes a line a notice from its row (it moves to the top), then takes it back. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aBoardManagerMakesALineANoticeFromItsRow(String screen) {
        signIn(screen, "browser-voter-" + screen);
        var list = "/boards/brw_line_" + screen;
        page.navigate(list);
        for (var text : new String[]{"공지로 올릴 한 줄", "보통 한 줄"}) {
            page.locator("#line-form input[name=text]").fill(text);
            page.locator("#line-form button[type=submit]").click();
            page.waitForURL(url -> url.contains("#line-"));
        }
        var older = page.locator(".line-row", new Page.LocatorOptions().setHasText("공지로 올릴 한 줄"));
        assertThat(older.locator(".line-notice-button")).containsText("공지로");
        older.locator(".line-notice-button").click();
        page.waitForURL(url -> url.contains("#line-"));
        var first = page.locator(".line-row").first();
        assertThat(first).hasClass(java.util.regex.Pattern.compile("notice-row"));
        assertThat(first.locator(".notice-mark")).isVisible();
        assertThat(first.locator(".line-words")).hasText("공지로 올릴 한 줄");
        assertThat(first.locator(".line-notice-button")).containsText("공지 해제");
        screenshot(screen + "-oneline-notice");
        expectNoSidewaysScroll(screen + "-oneline-notice");
        first.locator(".line-notice-button").click();
        page.waitForURL(url -> url.contains("#line-"));
        assertThat(page.locator(".line-row.notice-row")).hasCount(0);
    }

    /** A comment's address has its number once (?c=12): the page opens at the comment, and stays put when loaded again. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aCommentsAddressOpensThePageAtTheComment(String screen) {
        signIn(screen, "browser-board-" + screen);
        page.navigate("/boards/brw_keep/write");
        page.locator("#title").fill("댓글 주소 " + screen);
        page.locator("#article-body").fill("긴 글\n".repeat(60));
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL(url -> url.matches(".*/boards/brw_keep/\\d+"));
        var post = page.url();
        var addresses = new java.util.ArrayList<String>();
        for (int i = 1; i <= 3; i++) {
            page.navigate(post);
            page.locator("#comment-form-content").fill(i + "번 댓글\n" + "줄\n".repeat(40) + "끝");
            page.locator("#comment-form button[type=submit]").click();
            page.waitForURL(url -> url.matches(java.util.regex.Pattern.quote(post) + "\\?c=\\d+"));
            addresses.add(page.url());
        }
        var second = addresses.get(1);
        var comment = "document.getElementById('comment-" + second.substring(second.indexOf('=') + 1) + "')";
        page.navigate("/");
        page.navigate(second);
        page.waitForFunction("() => Math.abs(" + comment + ".getBoundingClientRect().top) < 120");
        assertThat(page).hasURL(second);

        page.evaluate("() => window.scrollTo(0, 0)");
        page.waitForFunction("() => window.scrollY === 0");
        page.reload();
        page.waitForTimeout(300);
        org.assertj.core.api.Assertions.assertThat((Boolean) page.evaluate("() => window.scrollY < 50"))
                .as("loaded again: where the reader was").isTrue();
        assertThat(page).hasURL(second);
    }

    /**
     * Q&A (points off here): another member answers, the asker chooses the answer after the confirm prompt, it is
     * marked as chosen and the list says the question is done.
     */
    @Test
    void anAskerChoosesAnAnswer() {
        signIn("desktop", "browser-board-desktop");
        page.navigate("/boards/brw_qna/write");
        page.locator("#title").fill("브라우저 질문");
        page.locator("#article-body").fill("질문 내용");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_qna/*");
        var question = page.url();
        assertThat(page.locator(".qna-choose-button")).hasCount(0);

        signIn("desktop", "browser-voter-desktop");
        page.navigate(question);
        page.locator("#comment-form-content").fill("브라우저 답변");
        page.locator("#comment-form button[type=submit]").click();
        page.waitForURL(url -> url.contains("?c="));
        assertThat(page.locator(".qna-choose-button")).hasCount(0);

        signIn("desktop", "browser-board-desktop");
        page.navigate(question);
        var empty = page.locator(".comment .qna-choose-button").boundingBox();
        stampClearOfTheText(".qna-choose-button");
        screenshot("desktop-qna-choose");
        page.locator(".comment .qna-choose-button").click();
        agree();
        page.waitForURL(url -> url.contains("?c="));
        // The stamp stands where the button was.
        var stamp = page.locator(".comment .qna-chosen").boundingBox();
        assertThat(stamp.x + stamp.width / 2).isCloseTo(empty.x + empty.width / 2, within(6.0));
        stampClearOfTheText(".qna-chosen"); // around the stamp, not turned as it is
        assertThat(page.locator(".comment .qna-chosen")).containsText("채택된 답변");
        assertThat(page.locator(".qna-choose-button")).hasCount(0);
        screenshot("desktop-qna-chosen");
        // Once more under the question; its link goes to the comment on this page.
        assertThat(page.locator(".qna-answer .comment-content")).hasText("브라우저 답변");
        page.locator(".qna-answer a[data-to-comment]").click();
        assertThat(page.locator(".comment:focus .qna-chosen")).isVisible();
        page.navigate("/boards/brw_qna");
        assertThat(page.locator(".article-row .row-badge:visible")).hasText("채택됨");
        // In the last column, on one line with the views before it; the box makes the row no higher.
        var box = page.locator(".row-reward").boundingBox();
        var line = page.locator(".article-row > a").boundingBox();
        assertThat(box.x).isGreaterThan(line.x + line.width - 100);
        assertThat(box.y).isGreaterThan(line.y);
        assertThat(box.y + box.height).isLessThan(line.y + line.height);
        // On a phone the badge is at the end of the author's line (user decision 2026-12-29), and takes nothing from the title.
        page.setViewportSize(360, 740);
        var badge = page.locator(".article-row .row-badge:visible");
        assertThat(badge).hasText("채택됨");
        var place = badge.boundingBox();
        var row = page.locator(".article-row > a").boundingBox();
        var title = page.locator(".article-row .title-line").boundingBox();
        assertThat(place.y).isGreaterThanOrEqualTo(title.y + title.height);
        assertThat(place.x + place.width).isCloseTo(row.x + row.width - 16, within(1.5));
        var count = page.locator(".article-row .comment-mark").boundingBox();
        assertThat(count.y).as("the count after the title").isLessThan(title.y + title.height);
    }

    /** On a phone and on a wide screen the stamp's round, higher than the line it stands on, does not lie on the comment. */
    private void stampClearOfTheText(String round) {
        for (int width : new int[] {360, 1280}) {
            page.setViewportSize(width, 800);
            var place = page.locator(".comment " + round).boundingBox();
            assertThat(place.y + place.height).as(round + " at " + width)
                    .isLessThanOrEqualTo(page.locator(".comment .comment-content").boundingBox().y + 3);
        }
    }

    /** A seller holds a 중고장터 trade, puts it back on sale and closes it (confirmed); it turns secret and is marked. */
    @Test
    void aSellerClosesATrade() {
        signIn("desktop", "browser-board-desktop");
        page.navigate("/boards/brw_market/write");
        page.locator("#title").fill("브라우저 중고 물건");
        page.locator("#article-body").fill("팝니다");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_market/*");
        var trade = page.url();
        assertThat(page.locator(".market-status")).hasText("판매중");
        page.locator(".market-hold").click();
        assertThat(page.locator(".market-status")).hasText("보류");
        assertThat(page.locator(".market-selling")).hasText("판매중");
        screenshot("desktop-market-hold");
        assertThat(page.locator("#market-counts")).isHidden();
        page.locator(".market-sales button").click();
        assertThat(page.locator("#market-counts .market-counts")).containsText("보류 1");
        page.keyboard().press("Escape");
        assertThat(page.locator("#market-counts")).isHidden();
        page.locator(".market-sold").click();
        agree();
        assertThat(page.locator(".market-status")).hasText("완료");
        assertThat(page.locator(".market-sold")).hasCount(0);
        assertThat(page.locator(".secret-mark").first()).isVisible();
        page.navigate("/boards/brw_market");
        var box = page.locator(".article-row.is-past .past-box");
        assertThat(box).hasText("완");
        assertThat(page.locator(".article-row .row-badge")).hasCount(0);
        assertThat(box.boundingBox().width).as("a square").isEqualTo(box.boundingBox().height).isEqualTo(20);
        page.setViewportSize(390, 844);
        assertThat(box.boundingBox().width).as("a square on a phone").isEqualTo(box.boundingBox().height).isEqualTo(20);
        page.navigate(trade);

        // Who may not open it stays on the list and is told under the title, though its letter stands in the lock's place.
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/boards/brw_market");
        page.locator(".article-row.is-past .post-title").click();
        assertThat(page.locator(".site-toast")).hasText("거래가 끝난 글입니다. (완료)");
        assertThat(page).hasURL(java.util.regex.Pattern.compile("/boards/brw_market$"));
    }

    /** The rules behind the question mark stay on the screen, and a check over the list is on the next time (phone and wide). */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void theRulesOpenOnTheScreenAndTheListsCheckStaysOn(String screen) {
        signIn(screen, "browser-board-" + screen);
        page.navigate("/boards/brw_market/write");
        page.locator("#title").fill("규칙이 있는 물건 " + screen);
        page.locator("#article-body").fill("팝니다");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_market/*");
        var rules = page.locator("#market-rules");
        assertThat(rules).isHidden();
        page.locator(".press-note-place .press-note-ask").click();
        assertThat(rules).isVisible();
        var box = rules.boundingBox();
        assertThat(box.x).isGreaterThanOrEqualTo(0);
        assertThat(box.x + box.width).isLessThanOrEqualTo(page.viewportSize().width);
        screenshot(screen + "-market-rules");
        page.keyboard().press("Escape");
        assertThat(rules).isHidden();

        page.navigate("/boards/brw_market");
        var check = page.locator(".list-check");
        assertThat(check).hasText("판매중만");
        assertThat(check).hasAttribute("aria-pressed", "false");
        check.click();
        assertThat(check).hasAttribute("aria-pressed", "true");
        page.navigate("/boards/brw_market");
        assertThat(check).isVisible();
        assertThat(check).hasAttribute("aria-pressed", "true");
        screenshot(screen + "-market-check");
        check.click();
        assertThat(check).hasAttribute("aria-pressed", "false");
    }

    /** A 구인 post starts with a closing date, is closed by its poster (confirmed) and shows only the notice to others. */
    @Test
    void aPosterClosesAJob() {
        signIn("desktop", "browser-board-desktop");
        page.navigate("/boards/brw_jobs/write");
        assertThat(page.locator("#extra-deadline")).not().hasValue("");
        page.locator("#title").fill("브라우저 구인");
        page.locator("#article-body").fill("브라우저 연락처");
        page.locator("main form[method=post] button[type=submit]").click();
        page.waitForURL("**/boards/brw_jobs/*");
        var job = page.url();
        assertThat(page.locator(".job-status")).hasText("모집중");
        page.locator(".job-close").click();
        agree();
        assertThat(page.locator(".job-status")).hasText("마감됨");
        assertThat(page.locator(".job-close")).hasCount(0);

        signIn("desktop", "browser-voter-desktop");
        page.navigate(job);
        assertThat(page.locator(".closed-notice")).hasText("마감된 공고입니다.");
        assertThat(page.locator("main article .list-button:visible")).hasCount(2);
        assertThat(page.locator("main")).not().containsText("브라우저 연락처");
        screenshot("desktop-job-closed");
    }
}
