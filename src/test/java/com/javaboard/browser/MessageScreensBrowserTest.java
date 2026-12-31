package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.message.MessageService;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.FilePayload;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Messages in headless Chromium on a small phone and on a desktop: the ✉ link opens the message window (a popup on
 * desktops, a tab on phones), typed receivers become checked names, leaving with text not sent yet asks first
 * (site-ui/messages.js), and reading a message in the window clears the ✉ and 알림 badges of the page that opened it
 * (site-ui/common.js). Nothing scrolls sideways. Screenshots go to build/browser-screenshots.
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

    @Autowired
    private MessageService messages;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            var group = new BoardGroup("brmsg_group", "쪽지 화면 그룹", 0, true);
            entityManager.persist(group);
            var board = new Board(group, "brmsg_scraps", new BoardSettings("스크랩 되는 곳", null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true));
            entityManager.persist(board);
            entityManager.createQuery("update Board b set b.useScrap = true where b.id = :id").setParameter("id", board.getId()).executeUpdate();
            entityManager.persist(AclPolicy.allow("BOARD_GROUP", String.valueOf(group.getId()), AclPermission.LIST, AclSubjectType.LEVEL, "2"));
            var sellers = new UserGroup("BRMSG_SELLERS", "쪽지판매자", null);
            entityManager.persist(sellers);
            var restricted = userRepository.save(new User("browser-msg-level1", passwordEncoder.encode(PASSWORD)));
            restricted.changeMemberLevel(1);
            entityManager.persist(new UserProfile(restricted, "쪽지레벨일"));
            for (var screen : new String[]{"mobile", "desktop"}) {
                for (var role : new String[]{"from", "to"}) {
                    var user = userRepository.save(new User("browser-msg-" + role + "-" + screen, passwordEncoder.encode(PASSWORD)));
                    entityManager.persist(new UserProfile(user, "쪽지" + role + screen));
                    if (role.equals("to")) {
                        entityManager.persist(new UserGroupMember(user, sellers));
                    }
                }
            }
            for (var member : new String[]{"full", "sender", "photo-mobile", "photo-desktop", "album"}) {
                var user = userRepository.save(new User("browser-msg-" + member, passwordEncoder.encode(PASSWORD)));
                entityManager.persist(new UserProfile(user, "쪽지" + member));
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

    /**
     * The profile card is one line: the nickname, messages and notifications, which open from there. Pressed, it unfolds over
     * the menu, which keeps its place; pressed again, by a press elsewhere, with Escape or on another page it is folded.
     */
    private void expectAFoldedCardThatMovesNothing() {
        var card = page.locator("#profile-card");
        var toggle = card.locator(".profile-toggle");
        var signOut = card.locator("form[action='/logout']");
        var below = page.locator("#quick-icons");
        var place = below.boundingBox().y;
        for (var shown : List.of(toggle, card.locator(".message-link"), card.locator(".notification-link"))) {
            assertThat(shown).isVisible();
        }
        for (var folded : List.of(signOut, card.locator(".level-mark"), card.locator("a[href='/my']"))) {
            assertThat(folded).isHidden();
        }
        org.assertj.core.api.Assertions.assertThat(card.boundingBox().height).as("one line").isEqualTo(42);
        openProfileCard(page);
        assertThat(toggle).hasAttribute("aria-expanded", "true");
        org.assertj.core.api.Assertions.assertThat(below.boundingBox().y).as("the menu's place").isEqualTo(place);
        card.click(new Locator.ClickOptions().setPosition(5, 5));
        assertThat(signOut).isHidden();
        openProfileCard(page);
        page.mouse().click(5, 700);
        assertThat(signOut).isHidden();
        toggle.press("Enter");
        assertThat(signOut).isVisible();
        page.keyboard().press("Escape");
        assertThat(signOut).isHidden();
    }

    /** The member's group right under the name lines and in line with them: a small name as faint as the level, without a box around it. */
    private void expectThePlainGroupName(String faint) {
        var group = page.locator("#profile-card .profile-groups li");
        assertThat(group).hasText("쪽지판매자");
        org.assertj.core.api.Assertions.assertThat(List.of(style(group, "fontSize"), style(group, "color"), style(group, "backgroundColor"),
                style(group, "boxShadow"), style(group, "borderTopWidth"))).containsExactly("12px", faint, "rgba(0, 0, 0, 0)", "none", "0px");
        var names = page.locator("#profile-card .profile-username").boundingBox();
        var box = group.boundingBox();
        org.assertj.core.api.Assertions.assertThat(box.x).as("in line with the names").isCloseTo(names.x, within(1.0));
        org.assertj.core.api.Assertions.assertThat(box.y - names.y - names.height).as("right under it").isBetween(-2.0, 8.0);
    }

    /**
     * 쪽지, 알림, 스크랩, 마이페이지 and 로그아웃 on the profile card: one even row of icons, also with unread counts on two of them.
     * They are as faint as the level above them, so only the counts stand out, and dark under the mouse. The shortcut
     * below the card (회원순위) steps back in the same way; its name stays readable.
     */
    private void expectAnEvenAndFaintRowOfProfileButtons() {
        var buttons = page.locator("#profile-card :is(.message-link, .notification-link, .member-actions a, .member-actions button)");
        assertThat(buttons).hasCount(5);
        expectAFoldedCardThatMovesNothing();
        openProfileCard(page);
        var first = buttons.first().boundingBox();
        var faint = style(page.locator("#profile-card .level-mark"), "color");
        expectThePlainGroupName(faint);
        for (var button : buttons.all()) {
            var box = button.boundingBox();
            org.assertj.core.api.Assertions.assertThat(box.width).as("width").isCloseTo(first.width, within(0.5));
            org.assertj.core.api.Assertions.assertThat(box.height).as("height").isCloseTo(first.height, within(0.5));
            org.assertj.core.api.Assertions.assertThat(style(button, "color")).as("tone").isEqualTo(faint);
            assertThat(button).hasAttribute("title", Pattern.compile(".+"));
        }
        assertThat(page.locator("#profile-card").getByText("쪽지", new Locator.GetByTextOptions().setExact(true))).isHidden();
        assertThat(page.locator("#profile-card").getByText("알림", new Locator.GetByTextOptions().setExact(true))).isHidden();
        for (var count : page.locator("#profile-card :is(.message-badge, .notification-badge)").all()) {
            org.assertj.core.api.Assertions.assertThat(List.of(style(count, "color"), style(count, "backgroundColor"))).doesNotContain(faint);
        }
        buttons.first().hover();
        org.assertj.core.api.Assertions.assertThat(style(buttons.first(), "color")).isNotEqualTo(faint);

        page.keyboard().press("Escape"); // The unfolded card lies over the shortcuts.
        var shortcut = page.locator("#ranking-link");
        var picture = shortcut.locator("svg");
        var name = shortcut.locator("span");
        org.assertj.core.api.Assertions.assertThat(style(picture, "color")).isEqualTo(faint).isNotEqualTo(style(name, "color"));
        org.assertj.core.api.Assertions.assertThat(style(name, "fontSize")).as("small text of the sidebar").isEqualTo("12px");
        shortcut.hover();
        org.assertj.core.api.Assertions.assertThat(style(picture, "color")).isEqualTo(style(name, "color")).isNotEqualTo(faint);
    }

    /** Clicks the ✉ link (the sidebar card's, on a phone the header's) and returns the message window it opens. */
    private Page openMessages() {
        var window = page.waitForPopup(() -> page.locator(".message-link:visible").click());
        window.waitForURL("**/messages/inbox");
        return window;
    }

    /** The message window at the message form: the cursor is at its start, but not on a phone (it would open the keyboard). */
    private Page openMessageForm(String screen) {
        var window = openMessages();
        window.locator(".message-tab[href='/messages/write']").click();
        window.waitForURL("**/messages/write");
        var receiver = assertThat(window.locator("#recipient-input"));
        (screen.equals("mobile") ? receiver.not() : receiver).isFocused();
        return window;
    }

    private static double top(com.microsoft.playwright.Locator element) {
        return element.boundingBox().y;
    }

    private static double right(Locator element) {
        var box = element.boundingBox();
        return box.x + box.width;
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
        // Asks for a change of size are counted: the window keeps the size it opened with.
        context.addInitScript("window.resizeTo = window.resizeBy = () => localStorage.setItem('test.resized', 'yes');");
        var window = openMessages();
        var features = (String) page.evaluate("window.messageWindowFeatures");
        var left = ((Number) page.evaluate("Math.round(window.screenX + 40)")).intValue();
        var top = ((Number) page.evaluate("Math.round(window.screenY + 40)")).intValue();
        org.assertj.core.api.Assertions.assertThat(features).contains("left=" + left + ",top=" + top);
        // The link pressed again while the window is open shows the received messages in it, without opening it anew.
        window.locator(".message-tab[href='/messages/write']").click();
        window.waitForURL("**/messages/write");
        page.evaluate("window.messageWindowFeatures = null");
        page.locator(".message-link:visible").click();
        window.waitForURL("**/messages/inbox");
        window.waitForLoadState();
        org.assertj.core.api.Assertions.assertThat(page.evaluate("window.messageWindowFeatures")).isNull();
        org.assertj.core.api.Assertions.assertThat(page.evaluate("localStorage.getItem('test.resized')")).as("size changed").isNull();
        window.close();
        openMessages().close();
        org.assertj.core.api.Assertions.assertThat((String) page.evaluate("window.messageWindowFeatures")).isEqualTo(features);
    }

    /** Pressing elsewhere never loses a message being written without asking, in the window or on the page behind it. */
    @Test
    void whatIsWrittenStaysUntilTheMemberLetsItGo() {
        signIn("desktop", "browser-msg-sender");
        var window = openMessageForm("desktop");
        window.keyboard().type("쪽지full");
        window.keyboard().press("Tab");
        assertThat(window.locator(".recipient-chip")).containsText("쪽지full");
        assertThat(window.locator("#title")).isFocused();
        var body = window.locator("#message-body");
        body.fill("쓰던 글");

        // ✉ only brings the window back, also from the next page of the site.
        page.locator(".message-link:visible").click();
        page.navigate("/");
        page.locator(".message-link:visible").click();
        org.assertj.core.api.Assertions.assertThat(context.pages()).as("one message window").hasSize(2);
        assertThat(body).hasValue("쓰던 글");
        var asked = window.locator(".ask-box");
        assertThat(asked).hasCount(0);

        // The window's own ways out ask, and 취소 goes on writing.
        for (var way : new String[]{".message-tab[href='/messages/inbox']", ".message-send a", "#popup-close"}) {
            window.locator(way).click();
            assertThat(asked).containsText("쓰던 쪽지를 지우고 나갈까요?");
            screenshotOf(window, "message-leaving");
            window.locator(".ask-box-no").click();
            assertThat(asked).hasCount(0);
            assertThat(body).isFocused();
        }

        // So does another member's "쪽지 쓰기" on the page behind.
        page.evaluate("document.querySelectorAll('.message-link').forEach(link => link.href = '/messages/write?to=' + encodeURIComponent('쪽지todesktop'))");
        page.locator(".message-link:visible").click();
        assertThat(asked).hasCount(1);
        assertThat(body).hasValue("쓰던 글");
        window.locator(".ask-box-yes").click();
        window.waitForURL("**/messages/write?to=*");
        assertThat(window.locator(".recipient-chip")).containsText("쪽지todesktop");
        assertThat(body).hasValue("");

        // Nothing written, nothing asked.
        window.locator(".message-tab[href='/messages/inbox']").click();
        window.waitForURL("**/messages/inbox");
    }

    /**
     * Photos chosen for a message: the button keeps its place whatever is chosen, what is too many is said and left out, a
     * refused message keeps them, and they are shown under the text once sent. The form still fits its window.
     */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void photosAreChosenSentAndShown(String screen) {
        signIn(screen, "browser-msg-photo-" + screen);
        var window = openMessageForm(screen);
        window.setViewportSize(screen.equals("mobile") ? 360 : 760, screen.equals("mobile") ? 700 : 600);
        window.locator("#recipient-input").fill("쪽지album");
        window.locator("#title").fill("사진 쪽지 " + screen);
        assertThat(window.locator(".recipient-chip")).hasCount(1);
        var add = window.locator(".message-photo-add");
        var place = add.boundingBox();
        // A phone shows the button's sign alone; its name stays for a screen reader.
        assertThat(add).hasAccessibleName("사진 첨부");
        org.assertj.core.api.Assertions.assertThat(add.locator("span").boundingBox().width > 1).isEqualTo(screen.equals("desktop"));
        var files = new FilePayload[]{picture("메인보드_앞면.png"), picture("메인보드_뒷면.png"),
                picture("이름이 아주 길어서 한 줄에 다 들어가지 않는 사진 파일 이름입니다 정말로.png"), picture("넷째.png")};
        window.locator("#message-files").setInputFiles(files);
        assertThat(window.locator(".message-photo")).hasCount(3);
        assertThat(window.locator(".message-photo-notice")).hasText("사진은 3장까지 붙일 수 있습니다.");
        assertThat(add).isDisabled();
        window.locator(".message-photo button").nth(1).click();
        assertThat(window.locator(".message-photo-notice")).isEmpty();
        window.locator("#message-files").setInputFiles(picture("옆면.png"));
        assertThat(window.locator(".message-photo-name")).hasCount(3);
        assertThat(window.locator(".message-photo img").last()).hasAttribute("src", Pattern.compile("^data:image/jpeg.*"));
        org.assertj.core.api.Assertions.assertThat(add.boundingBox().x).as("the button stays in front").isEqualTo(place.x);
        org.assertj.core.api.Assertions.assertThat(add.boundingBox().width).isEqualTo(place.width);
        org.assertj.core.api.Assertions.assertThat(window.evaluate("""
                () => [document.documentElement.scrollHeight - innerHeight, document.documentElement.scrollWidth - innerWidth]"""))
                .as("nothing to scroll").isEqualTo(List.of(0, 0));
        // One line of buttons, the photos under it, the site's notice last.
        org.assertj.core.api.Assertions.assertThat(window.evaluate("""
                () => {
                    const box = name => document.querySelector(name).getBoundingClientRect();
                    const [add, cancel, send, photos, notice] = [".message-photo-add", ".message-send a", ".message-send button",
                        ".message-photo-list", "#message-notice"].map(box);
                    return [add.top === cancel.top && cancel.top === send.top, add.right < cancel.left && cancel.right < send.left,
                        photos.top >= send.bottom, notice.top >= photos.bottom];
                }""")).isEqualTo(List.of(true, true, true, true));
        screenshotOf(window, "message-photos-" + screen);

        // Refused (no text): said at its box, with the photos still there.
        window.locator(".message-send button").click();
        assertThat(window.locator("#content-error")).isVisible();
        assertThat(window.locator(".message-photo")).hasCount(3);
        assertThat(window.locator(".message-send button")).isEnabled();
        window.locator("#message-body").fill("사진 보냅니다.");
        window.locator(".message-send button").click();
        window.waitForURL("**/messages/sent?sent=1");
        assertThat(window.locator(".message-has-photos").first()).isVisible();
        screenshotOf(window, "message-photos-list-" + screen);
        window.locator(".message-line").first().click();
        assertThat(window.locator(".message-photo-files a")).hasCount(3);
        window.waitForFunction("() => [...document.querySelectorAll('.message-photo-files img')].every(image => image.naturalWidth > 0)");
        screenshotOf(window, "message-photos-view-" + screen);
    }

    private static FilePayload picture(String name) {
        try {
            var image = new java.awt.image.BufferedImage(800, 600, java.awt.image.BufferedImage.TYPE_INT_RGB);
            image.createGraphics().fillRect(100, 100, 400, 300);
            var out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, "png", out);
            return new FilePayload(name, "image/png", out.toByteArray());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Leaving the box while a Korean syllable is still being put together adds the name once, whole. */
    @Test
    void aKoreanNicknameStillBeingTypedIsAddedWhole() {
        signIn("desktop", "browser-msg-sender");
        var window = openMessageForm("desktop");
        var keyboard = new ComposingKeyboard(window);
        keyboard.put("쪽지ful");
        keyboard.compose("l");
        window.locator("#title").click();
        assertThat(window.locator(".recipient-chip span")).hasText("쪽지full");
        assertThat(window.locator("#recipient-input")).hasValue("");

        // So does "추가", shown while something is typed; the cursor stays for the next name.
        window.locator("[data-remove]").click();
        assertThat(window.locator("[data-put]")).isHidden();
        keyboard.put("쪽지ful");
        keyboard.compose("l");
        screenshotOf(window, "message-put");
        window.locator("[data-put]").click();
        assertThat(window.locator(".recipient-chip span")).hasText("쪽지full");
        assertThat(window.locator("#recipient-input")).hasValue("");
        assertThat(window.locator("#recipient-input")).isFocused();
        assertThat(window.locator("[data-put]")).isHidden();
    }

    /** Ten messages, the page links and the note under them fit the window as it opens. */
    @Test
    void aFullPageOfMessagesFitsTheMessageWindow() {
        var sender = userRepository.findByUsername("browser-msg-sender").orElseThrow().getId();
        for (int i = 1; i <= 11; i++) {
            var form = new MessageForm(List.of("쪽지full"), "목록 " + i);
            form.setContent("내용");
            messages.send(sender, form);
        }
        signIn("desktop", "browser-msg-full");
        page.locator("#login-alert button[type=submit]").click();
        var window = openMessages();
        window.setViewportSize(760, 600);
        assertThat(window.locator(".message-row")).hasCount(10);
        assertThat(window.locator(".message-pages")).isVisible();
        org.assertj.core.api.Assertions.assertThat(window.evaluate("document.documentElement.scrollHeight - window.innerHeight"))
                .as("nothing to scroll").isEqualTo(0);
        screenshotOf(window, "message-full-page");
    }

    /**
     * The boxes to tick, the count and the magnifier share the one faint tone, so the names and titles stand out; a ticked
     * box takes the main colour. The magnifier stands at the row's end, over the dates.
     */
    private void expectAQuietHeadRow(Page window) {
        var tone = style(window.locator(".search-open"), "color");
        var box = window.locator(".message-check").first();
        org.assertj.core.api.Assertions.assertThat(List.of(style(box, "borderTopColor"),
                style(window.locator("#select-all"), "borderTopColor"), style(window.locator(".message-total"), "color"))).containsOnly(tone);
        org.assertj.core.api.Assertions.assertThat(style(window.locator(".message-title").first(), "color")).isNotEqualTo(tone);
        box.check();
        org.assertj.core.api.Assertions.assertThat(style(box, "borderTopColor")).isEqualTo(style(box, "backgroundColor")).isNotEqualTo(tone);
        box.uncheck();
        org.assertj.core.api.Assertions.assertThat(right(window.locator(".search-open svg"))).as("in line with the dates")
                .isCloseTo(right(window.locator(".message-line > :last-child").first()), within(2.0));
    }

    /**
     * The window is one sheet: no box, ground of its own or line around or between what it shows, and all of it starts under the
     * window's name and ends under its 닫기.
     */
    private void expectOneSheet(Page window, String name) {
        var wrong = window.evaluate("""
                () => {
                    const main = document.querySelector("#content"), sheet = main.getBoundingClientRect(), style = part => getComputedStyle(part);
                    const boxed = part => style(part).boxShadow !== "none" || style(part).backgroundColor !== "rgba(0, 0, 0, 0)"
                        || ["Top", "Right", "Bottom", "Left"].some(side => style(part)[`border${side}Width`] !== "0px");
                    const text = selector => {
                        const range = document.createRange();
                        range.selectNodeContents(document.querySelector(selector));
                        return range.getBoundingClientRect();
                    };
                    const wrong = [...main.querySelectorAll(":scope > *, :scope > * > :not(input), ul, .message-row")].filter(boxed).map(part => part.outerHTML.slice(0, 90));
                    if (style(document.body).backgroundColor !== style(document.querySelector("header")).backgroundColor) {
                        wrong.push("another ground under the header");
                    }
                    const off = {name: text("header p").left - sheet.left, tab: text(".message-tab").left - sheet.left};
                    if (!document.querySelector("#popup-close").hidden) {
                        off.close = text("#popup-close").right - sheet.right;
                    }
                    return wrong.concat(Object.entries(off).filter(([, by]) => Math.abs(by) > 1.5).map(([what, by]) => `${what} off by ${by}`));
                }""");
        org.assertj.core.api.Assertions.assertThat((List<?>) wrong).as(name).isEmpty();
    }

    private void screenshotOf(Page window, String name) {
        var opener = page;
        page = window;
        screenshot(name);
        page = opener;
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberSendsAndTheReceiverReadsInTheMessageWindow(String screen) {
        signIn(screen, "browser-msg-from-" + screen);
        var window = openMessageForm(screen);
        // A nickname nobody has comes back to be corrected.
        var input = window.locator("#recipient-input");
        input.fill("없는닉네임");
        input.press("Enter");
        assertThat(window.locator("#recipient-status")).containsText("쪽지를 받을 수 없는 회원입니다");
        assertThat(window.locator(".recipient-chip")).hasCount(0);
        assertThat(input).hasValue("없는닉네임");
        input.fill("쪽지to" + screen);
        input.press("Enter");
        assertThat(window.locator(".recipient-chip")).hasCount(1);
        assertThat(window.locator(".recipient-chip")).containsText("쪽지to" + screen);
        assertThat(input).hasValue("");
        window.locator("#title").fill("브라우저 쪽지");
        window.locator("#message-body").fill("첫 줄\n둘째 줄");
        page = window;
        screenshot(screen + "-message-write");
        expectOneSheet(window, "write");
        expectSendButtonWithoutScrolling(screen);
        expectNoSidewaysScroll(screen + "-message-write");
        window.locator("main form button[type=submit]").click();
        window.waitForURL("**/messages/sent?sent=1");
        assertThat(window.locator(".message-row")).hasCount(1);
        assertThat(window.locator(".message-read")).hasText("안 읽음");
        // Searching the box by title: the magnifier opens the search in the head row, so the list does not move, and the
        // button that closes it stands where the magnifier was.
        var search = window.locator("#search-fold");
        var top = top(window.locator(".message-row").first());
        var magnifier = right(window.locator(".search-open"));
        assertThat(search).isHidden();
        window.locator(".search-open").click();
        assertThat(window.locator("#search-query")).isFocused();
        org.assertj.core.api.Assertions.assertThat(right(window.locator(".search-close"))).as("closes where it opened")
                .isCloseTo(magnifier, within(0.5));
        org.assertj.core.api.Assertions.assertThat(top(window.locator(".message-row").first())).isEqualTo(top);
        var share = search.boundingBox().width / window.locator(".search-bar").boundingBox().width;
        org.assertj.core.api.Assertions.assertThat(share).as("half of the row, all of it on a phone")
                .isBetween(screen.equals("mobile") ? 0.99 : 0.45, screen.equals("mobile") ? 1.05 : 0.51);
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
            expectAnEvenAndFaintRowOfProfileButtons();
        }
        var opener = page;
        window = openMessages();
        page = window;
        screenshot(screen + "-message-inbox");
        expectNoSidewaysScroll(screen + "-message-inbox");
        expectAQuietHeadRow(window);
        expectOneSheet(window, "list");
        // One line of name, title and date in the window; on a phone the title is under the name.
        assertThat(window.locator(".message-unread")).hasCount(1);
        expectASmallLetterHighAfter(window.locator(".message-title").first(), window.locator(".message-unread"));
        var nameTop = top(window.locator(".message-counterpart").first());
        var titleTop = top(window.locator(".message-title").first());
        org.assertj.core.api.Assertions.assertThat(titleTop - nameTop).as("title under the name")
                .isBetween(screen.equals("mobile") ? 12.0 : -3.0, screen.equals("mobile") ? 30.0 : 3.0);
        window.locator(".message-row a").first().click();
        window.waitForURL(url -> url.matches(".*/messages/\\d+$"));
        assertThat(window.locator(".message-content")).hasText("첫 줄\n둘째 줄");
        screenshot(screen + "-message-view");
        expectOneSheet(window, "view");
        expectNoSidewaysScroll(screen + "-message-view");
        // Reading it in the window clears the opener's badges: the message's and its notification's.
        assertThat(opener.locator("[data-unread-badge]:visible")).hasCount(0);
        assertThat(opener.locator(".notification-badge:visible")).hasCount(0);
        assertThat(opener.locator(".message-link:visible")).hasAttribute("aria-label", "쪽지");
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
        assertThat(window.locator(".message-to-name")).hasText("쪽지from" + screen);
        assertThat(window.locator("#recipient-input")).hasCount(0);
        var body = window.locator("#message-body");
        if (screen.equals("desktop")) {
            assertThat(body).isFocused();
        }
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
