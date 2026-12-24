package com.javaboard.browser;

import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Messages in headless Chromium on a small phone and on a desktop: the ✉ link opens the message window (a popup on
 * desktops, a tab on phones), receivers are added as checked names (site-ui/messages.js), and reading a message in
 * the window clears the ✉ badge of the page that opened it (site-ui/common.js). Nothing scrolls sideways.
 * Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class MessageScreensBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!message";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            var restricted = userRepository.save(new User("browser-msg-level1", passwordEncoder.encode(PASSWORD)));
            restricted.changeMemberLevel(1);
            entityManager.persist(new UserProfile(restricted, "쪽지레벨일"));
            for (var screen : new String[]{"mobile", "desktop"}) {
                for (var role : new String[]{"from", "to"}) {
                    var user = userRepository.save(new User("browser-msg-" + role + "-" + screen, passwordEncoder.encode(PASSWORD)));
                    entityManager.persist(new UserProfile(user, "쪽지" + role + screen));
                }
            }
        });
    }

    private void signIn(String screen, String username) {
        openPage(screen.equals("mobile")
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        page.locator("#username").fill(username);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
    }

    /** 쪽지, 알림, 마이페이지 and 로그아웃 on the profile card: one even 2×2 of icons, also with unread counts on two of them. */
    private void expectOneSizeOfProfileButtons() {
        var buttons = page.locator("#profile-card :is(.message-link, .notification-link, .member-actions a, .member-actions button)");
        assertThat(buttons).hasCount(4);
        var first = buttons.first().boundingBox();
        for (var button : buttons.all()) {
            var box = button.boundingBox();
            org.assertj.core.api.Assertions.assertThat(box.width).as("width").isCloseTo(first.width, within(0.5));
            org.assertj.core.api.Assertions.assertThat(box.height).as("height").isCloseTo(first.height, within(0.5));
            assertThat(button).hasAttribute("title", Pattern.compile(".+"));
        }
        assertThat(page.locator("#profile-card").getByText("쪽지", new Locator.GetByTextOptions().setExact(true))).isHidden();
        assertThat(page.locator("#profile-card").getByText("알림", new Locator.GetByTextOptions().setExact(true))).isHidden();
    }

    /** Clicks the ✉ link (the sidebar card's, on a phone the header's) and returns the message window it opens. */
    private Page openMessages() {
        var window = page.waitForPopup(() -> page.locator(".message-link:visible").click());
        window.waitForLoadState();
        return window;
    }

    private static double top(com.microsoft.playwright.Locator element) {
        return element.boundingBox().y;
    }

    /** The whole form, its send button included, fits a small message window (or phone) without scrolling. */
    private void expectSendButtonWithoutScrolling(String screen) {
        var before = page.viewportSize();
        if (screen.equals("mobile")) {
            page.setViewportSize(360, 667);
        } else {
            page.setViewportSize(744, 560);
        }
        Boolean fits = (Boolean) page.evaluate("document.documentElement.scrollHeight <= window.innerHeight");
        org.assertj.core.api.Assertions.assertThat(fits).as(screen + " message form fits its window").isTrue();
        page.setViewportSize(before.width, before.height);
    }

    @Test
    void aLevelOneMemberHasNoMessages() {
        signIn("desktop", "browser-msg-to-desktop");
        assertThat(page.locator("#site-sidebar-column .message-link")).isVisible();
        screenshot("messages-level2-sidebar");

        signIn("desktop", "browser-msg-level1");
        assertThat(page.locator(".message-link")).hasCount(0);
        screenshot("messages-level1-sidebar");
        expectStatus(403);
        page.navigate("/messages/inbox");
        assertThat(page.locator("body")).containsText("이용이 제한된 회원입니다.");
        screenshot("messages-level1-inbox");
    }

    @Test
    void theMessageWindowOpensAtTheTopLeftOfTheBrowserWindow() {
        signIn("desktop", "browser-msg-to-desktop");
        page.evaluate("""
                () => { const open = window.open;
                        window.open = (...args) => { window.messageWindowFeatures = args[2]; return open.apply(window, args); }; }""");
        // Asks for a change of size are counted: opening at the right height, the window needs none.
        context.addInitScript("window.resizes = 0; window.resizeTo = () => { window.resizes++; };");
        openMessages().close();
        var features = (String) page.evaluate("window.messageWindowFeatures");
        var left = ((Number) page.evaluate("Math.round(window.screenX + 40)")).intValue();
        var top = ((Number) page.evaluate("Math.round(window.screenY + 40)")).intValue();
        org.assertj.core.api.Assertions.assertThat(features).contains("left=" + left + ",top=" + top);
        // It opens at the height the received messages last fitted the window to, whatever its other pages need, and
        // stays so: it does not open big and shrink, nor the other way.
        var fitted = ((Number) page.evaluate("JSON.parse(localStorage.getItem('javaboard.messageWindowHeights'))['/messages/inbox']")).intValue();
        org.assertj.core.api.Assertions.assertThat(fitted).isGreaterThanOrEqualTo(480);
        page.evaluate("""
                height => { const heights = JSON.parse(localStorage.getItem('javaboard.messageWindowHeights'));
                            heights['/messages/sent'] = height + 100;
                            localStorage.setItem('javaboard.messageWindowHeights', JSON.stringify(heights)); }""", fitted);
        var window = openMessages();
        org.assertj.core.api.Assertions.assertThat((String) page.evaluate("window.messageWindowFeatures"))
                .contains("height=" + Math.min(((Number) page.evaluate("screen.availHeight")).intValue(), fitted) + ",");
        org.assertj.core.api.Assertions.assertThat(((Number) window.evaluate("window.resizes")).intValue()).as("changes of size after opening").isZero();
        window.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberSendsAndTheReceiverReadsInTheMessageWindow(String screen) {
        signIn(screen, "browser-msg-from-" + screen);
        var window = openMessages();
        window.locator(".message-tab[href='/messages/write']").click();
        window.waitForURL("**/messages/write");

        var input = window.locator("#recipient-input");
        input.fill("없는닉네임");
        window.locator("#recipient-add").click();
        assertThat(window.locator("#recipient-status")).containsText("쪽지를 받을 수 없는 회원입니다");
        input.fill("쪽지to" + screen);
        input.press("Enter");
        assertThat(window.locator(".recipient-chip")).hasCount(1);
        assertThat(window.locator(".recipient-chip")).containsText("쪽지to" + screen);
        assertThat(input).hasValue("");
        window.locator("#title").fill("브라우저 쪽지");
        window.locator("#message-body").fill("첫 줄\n둘째 줄");
        page = window;
        screenshot(screen + "-message-write");
        expectSendButtonWithoutScrolling(screen);
        expectNoSidewaysScroll(screen + "-message-write");
        window.locator("main form button[type=submit]").click();
        window.waitForURL("**/messages/sent?sent=1");
        assertThat(window.locator(".message-row")).hasCount(1);
        assertThat(window.locator(".message-read")).hasText("안 읽음");
        // Searching the box by title: the magnifier opens the search in the head row, so the list does not move.
        var search = window.locator("#search-fold");
        var top = top(window.locator(".message-row").first());
        assertThat(search).isHidden();
        window.locator(".search-open").click();
        assertThat(window.locator("#search-query")).isFocused();
        org.assertj.core.api.Assertions.assertThat(top(window.locator(".message-row").first())).isEqualTo(top);
        var share = search.boundingBox().width / window.locator(".search-bar").boundingBox().width;
        org.assertj.core.api.Assertions.assertThat(share).as("half of the row, all of it on a phone")
                .isBetween(screen.equals("mobile") ? 0.99 : 0.45, screen.equals("mobile") ? 1.01 : 0.51);
        window.keyboard().press("Escape");
        assertThat(search).isHidden();
        assertThat(window.locator(".search-open")).isFocused();
        window.locator(".search-open").click();
        window.locator("#search-field").selectOption("TITLE");
        window.locator("#search-query").fill("브라우저");
        window.locator(".message-search button[type=submit]").click();
        window.waitForURL("**/messages/sent?field=TITLE&q=*");
        assertThat(window.locator(".message-row")).hasCount(1);
        assertThat(window.locator(".search-result")).containsText("검색 결과");
        org.assertj.core.api.Assertions.assertThat(top(window.locator(".message-row").first())).isEqualTo(top);
        screenshot(screen + "-message-search");
        expectNoSidewaysScroll(screen + "-message-search");
        context.close();
        context = null;

        signIn(screen, "browser-msg-to-" + screen);
        // The new message is also a notification, announced once after signing in.
        var alert = page.locator("#login-alert");
        assertThat(alert).isVisible();
        alert.locator("button[type=submit]").click();
        assertThat(alert).isHidden();
        assertThat(page.locator(".notification-badge:visible")).hasText("1");
        var badge = page.locator("[data-unread-badge]:visible");
        assertThat(badge).isVisible();
        assertThat(badge).hasText("1");
        if (screen.equals("desktop")) {
            expectOneSizeOfProfileButtons();
        }
        var opener = page;
        window = openMessages();
        page = window;
        screenshot(screen + "-message-inbox");
        expectNoSidewaysScroll(screen + "-message-inbox");
        // One line of name, title and date in the window; on a phone the title is under the name.
        assertThat(window.locator(".message-unread")).hasCount(1);
        var nameTop = top(window.locator(".message-counterpart").first());
        var titleTop = top(window.locator(".message-title").first());
        org.assertj.core.api.Assertions.assertThat(titleTop - nameTop).as("title under the name")
                .isBetween(screen.equals("mobile") ? 12.0 : -3.0, screen.equals("mobile") ? 30.0 : 3.0);
        window.locator(".message-row a").first().click();
        window.waitForURL(url -> url.matches(".*/messages/\\d+$"));
        assertThat(window.locator(".message-content")).hasText("첫 줄\n둘째 줄");
        screenshot(screen + "-message-view");
        expectNoSidewaysScroll(screen + "-message-view");
        // Reading it in the window clears the opener's badge.
        assertThat(opener.locator("[data-unread-badge]:visible")).hasCount(0);
        assertThat(window.locator("#popup-close")).isVisible();

        // Keeping it from its page; the kept box lists it. All four tabs fit a phone's width.
        window.locator("main button.message-keep").click();
        window.waitForURL(url -> url.matches(".*/messages/\\d+\\?kept=1$"));
        assertThat(window.locator("main button.message-keep")).hasText("보관 해제");
        window.locator(".message-tab[href='/messages/kept']").click();
        window.waitForURL("**/messages/kept");
        assertThat(window.locator(".message-row")).hasCount(1);
        Boolean tabsFit = (Boolean) window.locator("nav[aria-label='쪽지 메뉴']").evaluate("nav => nav.scrollWidth <= nav.clientWidth");
        org.assertj.core.api.Assertions.assertThat(tabsFit).as("tabs fit").isTrue();
        screenshot(screen + "-message-kept");
        expectNoSidewaysScroll(screen + "-message-kept");
        // Taking it out of the kept box asks nothing (only removing does).
        // The buttons show once a message is checked, in a place kept for them: the list stays where it was.
        var keep = window.locator("main button.message-keep");
        var before = top(window.locator(".message-row").first());
        assertThat(keep).isHidden();
        window.locator("#select-all").check();
        assertThat(window.locator(".message-check").first()).isChecked();
        assertThat(keep).isVisible();
        window.locator(".message-check").first().uncheck();
        assertThat(window.locator("#select-all")).not().isChecked();
        assertThat(keep).isHidden();
        window.locator(".message-check").first().check();
        assertThat(window.locator("#select-all")).isChecked();
        org.assertj.core.api.Assertions.assertThat(top(window.locator(".message-row").first())).isEqualTo(before);
        keep.click();
        window.waitForURL("**/messages/kept?unkept=1");
        assertThat(window.locator(".message-row")).hasCount(0);

        // An answer: the message answered goes under the text, once (site-ui/quote-button.js).
        window.navigate("/messages/inbox");
        window.locator(".message-row a").first().click();
        window.locator(".message-answer").click();
        var body = window.locator("#message-body");
        var quote = window.locator("#message-quote");
        assertThat(quote).hasText("이전 내용 가져오기");
        body.fill("답장입니다");
        quote.click();
        assertThat(quote).isDisabled();
        assertThat(body).hasValue("답장입니다\n\n----- 이전 쪽지 -----\n첫 줄\n둘째 줄");
        screenshot(screen + "-message-answer-quoted");
        expectSendButtonWithoutScrolling(screen);
        expectNoSidewaysScroll(screen + "-message-answer-quoted");
        body.fill("답장입니다");
        assertThat(quote).isEnabled();

        // A new message: one tap adds a member lately heard from, and removing them brings the button back.
        window.navigate("/messages/write");
        var recent = window.locator(".message-recent[data-nickname='쪽지from" + screen + "']");
        screenshot(screen + "-message-recent");
        expectNoSidewaysScroll(screen + "-message-recent");
        recent.click();
        assertThat(window.locator(".recipient-chip")).containsText("쪽지from" + screen);
        assertThat(recent).isHidden();
        window.locator(".recipient-chip button").click();
        assertThat(recent).isVisible();
    }
}
