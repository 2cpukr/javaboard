package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.message.MessageService;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A phone's pages as one sheet without boxes in headless Chromium (user decision 2026-12-28, phone-sheet.css and
 * phone-pages.css): every page starts with its name on one line, at the same height, with what it is for at the end of that
 * line; nothing has a frame. A post and a board's list are in the tests of theirs. Usernames start with "browser-page-",
 * board codes with "bsh_".
 */
@BrowserTest
class PhonePagesBrowserTest extends BrowserTestSupport {

    private static final String READER = "browser-page-reader";
    private static final String PASSWORD = "Br0wser!page";
    private static final String PHONE = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    @Autowired
    private MessageService messages;

    @Autowired
    private BoardGroupRepository boardGroups;

    @Autowired
    private BoardRepository boards;

    @BeforeAll
    void seed() {
        // Without any board there is no 게시판 on the bar to open, so the shortcuts stand over the page instead.
        var group = boardGroups.save(new BoardGroup("bsh_group", "한장 그룹", 0, true));
        var board = boards.save(new Board(group, "bsh_free",
                new BoardSettings("한장 자유게시판", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        aclPolicyRepository.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), AclPermission.LIST, AclSubjectType.LEVEL, "1"));
        members().member(READER, PASSWORD, "한장보는이");
        var sender = members().member("browser-page-sender", null, "한장쪽지친구");
        for (var title : List.of("먼저 보낸 쪽지", "나중에 보낸 쪽지")) {
            var form = new MessageForm(List.of("한장보는이"), title);
            form.setContent("내용입니다.");
            messages.send(sender.getId(), form);
        }
    }

    @BeforeEach
    void open() {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true).setUserAgent(PHONE));
        signInAs(READER, PASSWORD);
    }

    private static double middle(Locator part) {
        var box = part.boundingBox();
        return box.y + box.height / 2;
    }

    @Test
    void everyPageStartsWithItsNameAtOneHeightAndHasNoBoxes() {
        for (var address : List.of("/my", "/my/articles", "/my/comments", "/my/scraps", "/my/profile", "/notifications",
                "/search?q=아무것도", "/recent", "/rankings")) {
            page.navigate(address);
            var name = page.locator(".page-name:visible").first();
            assertThat(name).isInViewport();
            assertThat(middle(name)).as("the name of " + address).isCloseTo(22, within(1.0));
            assertThat(name.boundingBox().x).as("the edge of " + address).isCloseTo(16, within(1.0));
            assertThat(page.locator("#site-header")).isHidden();
            assertThat((List<?>) page.evaluate("""
                    () => [...document.querySelectorAll("#content .ring-1")].filter(box => box.offsetHeight
                        && (getComputedStyle(box).boxShadow.match(/ [1-9][0-9.]*px/) || parseFloat(getComputedStyle(box).borderTopWidth)))
                        .map(box => box.className)""")).as("boxes on " + address).isEmpty();
            expectNoSidewaysScroll(address);
        }
    }

    @Test
    void signingOutIsAtTheEndOfTheNameOfTheMembersOwnPage() {
        page.navigate("/my");
        var out = page.locator(".page-side button");
        assertThat(out).hasText("로그아웃");
        assertThat(middle(out)).as("on the line of the name").isCloseTo(middle(page.locator(".page-name:visible").first()), within(2.0));
        assertThat(out.boundingBox().height).as("room for a finger").isGreaterThanOrEqualTo(40);
        screenshot("phone-page-my");
        page.setViewportSize(1280, 740);
        assertThat(out).isHidden();
        page.setViewportSize(360, 740);
        out.click();
        assertThat(page.locator("#phone-bar a[href^='/login']")).isVisible();
    }

    @Test
    void theMessagesHaveTheirSearchAndTheirPenAtTheEndOfTheName() {
        page.navigate("/messages/inbox");
        var write = page.locator(".message-new");
        var search = page.locator(".search-open");
        assertThat(write).hasAccessibleName("쪽지 쓰기");
        assertThat(middle(write)).isCloseTo(middle(search), within(1.0));
        assertThat(middle(write)).as("on the line of the name").isCloseTo(22, within(1.0));
        // The title, and under it who and when.
        var row = page.locator(".message-row").first();
        assertThat(row.locator(".message-title")).hasText("나중에 보낸 쪽지");
        assertThat(middle(row.locator(".message-counterpart"))).isGreaterThan(middle(row.locator(".message-title")) + 10);
        expectNoSidewaysScroll("phone messages");
        screenshot("phone-page-messages");

        // What can be done with the ticked ones shows when one is ticked.
        var remove = page.locator(".message-selected button").first();
        assertThat(remove).isHidden();
        row.locator(".message-check").check();
        assertThat(remove).isVisible();
        screenshot("phone-page-messages-ticked");
        row.locator(".message-check").uncheck();
        assertThat(remove).isHidden();

        // How long they are kept waits behind the question mark (user decision 2026-12-27).
        var note = page.locator("#box-note");
        assertThat(note).isHidden();
        page.locator(".message-ask .press-note-ask").click();
        assertThat(note).isVisible();
        expectNoSidewaysScroll("the note about the box");
        page.keyboard().press("Escape");
        assertThat(note).isHidden();

        write.click();
        page.waitForURL("**/messages/write");
        var send = page.locator(".message-send button");
        assertThat(middle(send)).as("보내기 on the line of the name").isCloseTo(22, within(2.0));
        page.locator("#recipient-input").fill("한장쪽지친구");
        page.locator("#title").fill("폰에서 쓴 쪽지");
        page.locator("#message-body").fill("잘 받았습니다.");
        expectNoSidewaysScroll("phone message form");
        screenshot("phone-page-message-write");
        send.click();
        page.waitForURL("**/messages/sent?sent=1");
        assertThat(page.locator(".message-title").first()).hasText("폰에서 쓴 쪽지");
    }

    @Test
    void theNotificationsCanAllBeReadAndDeletedFromTheLineOfTheName() {
        page.navigate("/notifications");
        var all = page.locator(".at-name button:visible");
        assertThat(all.first()).isVisible();
        for (var button : all.all()) {
            assertThat(middle(button)).as(button.textContent()).isCloseTo(middle(page.locator("#notifications-title")), within(2.0));
        }
        var row = page.locator(".notification").first();
        assertThat(row).containsText("한장쪽지친구");
        assertThat(row.locator(".notification-delete")).isVisible();
        expectNoSidewaysScroll("phone notifications");
        screenshot("phone-page-notifications");
    }
}
