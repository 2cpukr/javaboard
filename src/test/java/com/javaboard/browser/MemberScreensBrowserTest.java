package com.javaboard.browser;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The member journey in headless Chromium on a small phone (360px, touch) and on a desktop screen: sign up, sign in
 * (landing on the home page), open the member page from the sidebar card, open 회원 정보 수정 and 회원 탈퇴 from its
 * buttons after confirming the password once more, and the blocked sign-in afterwards. Checks that nothing scrolls
 * sideways and that inputs and buttons are tall enough to tap. Screenshots go to build/browser-screenshots.
 * Opt-in, like every {@link BrowserTestSupport} test.
 */
@BrowserTest
class MemberScreensBrowserTest extends BrowserTestSupport {

    private static final String PASSWORD = "Br0wser!pass";
    private static final String SIGN_UP_BUTTON = ".sign-up form > button[type=submit]";
    private static final String NEW_PASSWORD = "Br0wser!new2";
    @Autowired
    private UserRepository userRepository;

    /** The look of the login page (사용자 결정 2027-01-01): the boxes stand joined, each with its name inside. */
    @Test
    void theSignUpFormIsOneColumnOfJoinedBoxesAndFitsALaptopWithoutScrolling() {
        openPage(new Browser.NewContextOptions().setViewportSize(1215, 640));
        page.navigate("/register");
        screenshot("register-laptop");
        expectTheBoxesJoined();
        // What a box takes stands in it, beside its name.
        for (var id : List.of("username", "password", "nickname")) {
            var hint = page.locator("#" + id + "-hint").boundingBox();
            var label = page.locator("label[for='" + id + "']").boundingBox();
            assertThat(hint.y).as(id + " hint in line with the name").isCloseTo(label.y, within(2.0));
            assertThat(hint.x).as(id + " hint after the name").isGreaterThan(label.x + label.width);
        }
        assertThat(page.locator(".sign-up-by-id .press-note-ask")).isHidden();
        var button = page.locator(SIGN_UP_BUTTON).boundingBox();
        assertThat(button.y + button.height).as("the button shows without scrolling").isLessThanOrEqualTo(640);

        // On a phone the question mark opens what the boxes take.
        page.setViewportSize(360, 740);
        page.reload();
        expectTheBoxesJoined();
        assertThat(page.locator("#username-hint")).isHidden();
        var notes = page.locator("#sign-up-notes");
        assertThat(notes).isHidden();
        page.locator(".sign-up-by-id .press-note-ask").click();
        assertThat(notes.locator("li")).hasCount(3);
        assertThat(notes).containsText("비밀번호는 8~72자");
        screenshot("register-mobile-notes");
        page.locator("#email").click();
        assertThat(notes).isHidden();
        expectNoSidewaysScroll(page.url());
    }

    private void expectTheBoxesJoined() {
        double above = 0;
        for (var id : List.of("username", "password", "passwordConfirm", "nickname", "email")) {
            var input = page.locator("#" + id).boundingBox();
            var label = page.locator("label[for='" + id + "']").boundingBox();
            assertThat(label.y).as(id + " name in its box").isBetween(input.y, input.y + input.height - label.height);
            if (above > 0) {
                assertThat(input.y).as(id + " joined to the box above").isCloseTo(above, within(1.5));
            }
            above = input.y + input.height;
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void aDifferentSecondPasswordIsToldOnLeavingItsBox(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
        page.navigate("/register");
        var again = page.locator("#passwordConfirm");
        var error = page.locator("#passwordConfirm-error");
        page.locator("#password").fill(PASSWORD);
        again.fill("Mismatch!9x");
        // Not while typing, nor when the eye button is pressed.
        assertThat(error).hasCount(0);
        page.locator("#passwordConfirm + button.password-reveal-button").click();
        assertThat(error).hasCount(0);

        page.locator("#nickname").click();
        assertThat(error).hasText("비밀번호가 서로 다릅니다.");
        assertThat(again).hasAttribute("aria-invalid", "true");
        assertThat(page.locator(".site-toast")).hasText("비밀번호가 서로 다릅니다.");
        expectNoSidewaysScroll(page.url());

        // Correcting either box takes the message away.
        page.locator("#password").fill("Mismatch!9x");
        assertThat(error).hasCount(0);
        assertThat(again).hasAttribute("aria-invalid", "false");
    }

    /** Every refused box is red, and the one the cursor is in says why in a small box over the page (user decision 2027-01-02). */
    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void aRefusedBoxSaysWhyUnderItselfAndNothingMoves(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
        page.navigate("/register");
        var height = page.locator(".sign-in-boxes").boundingBox().height;
        page.locator("#content button[type=submit]").click();
        var tip = page.locator(".field-tip");
        assertThat(tip).hasText("아이디를 입력하세요.");
        assertThat(page.locator("#username")).isFocused();
        assertThat(page.locator(":is(#username, #password, #nickname, #email, #agreeTerms)[aria-invalid=true]")).hasCount(5);
        org.assertj.core.api.Assertions.assertThat(page.locator(".sign-in-boxes").boundingBox().height).isCloseTo(height, within(1.0));
        screenshot("register-refused-" + width);

        page.locator("#email").click();
        assertThat(tip).hasText("이메일을 입력하세요.");
        page.keyboard().type("m");
        assertThat(tip).hasCount(0);
        assertThat(page.locator("#email")).hasAttribute("aria-invalid", "false");
        page.locator("#agreeTerms").focus();
        assertThat(tip).hasText("이용약관에 동의해 주세요.");
        page.locator("#agreeAll").check();
        assertThat(tip).hasCount(0);
        assertThat(page.locator("[type=checkbox][aria-invalid=true]")).hasCount(0);
        // What is still missing follows the typing.
        page.locator("#password").fill("abc");
        page.locator("#nickname").focus();
        page.locator("#password").focus();
        assertThat(tip).hasText("비밀번호에 더 필요한 것: 8자 이상, 숫자, 특수문자");
        page.locator("#password").fill("abcd1234");
        assertThat(tip).hasText("비밀번호에 더 필요한 것: 특수문자");
        expectNoSidewaysScroll(page.url());
    }

    /** With the keyboard alone: Tab passes the eye buttons, and leaving the second password box tells the difference. */
    @Test
    void tabGoesFromBoxToBoxAndADifferentPasswordIsTold() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/register");
        page.locator("#password").focus();
        page.keyboard().type(PASSWORD);
        page.keyboard().press("Tab");
        assertThat(page.locator("#passwordConfirm")).isFocused();
        page.keyboard().type("Mismatch!9x");
        page.keyboard().press("Tab");
        assertThat(page.locator("#nickname")).isFocused();
        assertThat(page.locator("#passwordConfirm-error")).hasText("비밀번호가 서로 다릅니다.");
        assertThat(page.locator(".site-toast")).hasText("비밀번호가 서로 다릅니다.");
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void aBoxTellsWhatIsWrongWithItOnLeavingIt(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
        page.navigate("/register");
        // Passing through an empty box says nothing.
        for (var id : List.of("username", "password", "passwordConfirm", "nickname", "email")) {
            page.locator("#" + id).focus();
        }
        page.locator("#agreeTerms").focus();
        assertThat(page.locator("[id$='-error']")).hasCount(0);

        expectTold("username", "abc", "아이디는 4~50자여야 합니다.", "abcd");
        expectTold("username", "한글아이디", "아이디는 영문·숫자·점·밑줄·하이픈만 됩니다.", "Abcd");
        expectTold("password", "abcd1234", "비밀번호에 더 필요한 것: 특수문자", "abcd1234!");
        expectTold("nickname", "a", "닉네임은 2~30자여야 합니다.", "ab");
        expectTold("nickname", "가,나", "닉네임에 쉼표(,)는 쓸 수 없습니다.", "가나");
        expectTold("nickname", "가  나", "닉네임에 띄어쓰기를 두 칸 이상 이어서 쓸 수 없습니다.", "가 나");
        expectTold("email", "member", "올바른 이메일 형식이 아닙니다.", "member@example.com");

        // What is still missing follows the typing.
        expectTold("password", "abc", "비밀번호에 더 필요한 것: 8자 이상, 숫자, 특수문자", null);
        page.locator("#password").fill("abcd1234");
        assertThat(page.locator("#password-error")).hasText("비밀번호에 더 필요한 것: 특수문자");
        expectNoSidewaysScroll(page.url());
    }

    /** Leaves the box with the wrong text, which is told, and puts it right (unless null), which takes the message away. */
    private void expectTold(String id, String wrong, String message, String right) {
        var box = page.locator("#" + id);
        var error = page.locator("#" + id + "-error");
        box.fill(wrong);
        assertThat(error).hasCount(0);
        page.locator("#agreeTerms").focus();
        assertThat(error).hasText(message);
        assertThat(page.locator(".site-toast")).hasText(message);
        if (right != null) {
            box.fill(right);
            assertThat(error).hasCount(0);
            assertThat(box).hasAttribute("aria-invalid", "false");
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {360, 1280})
    void theFormPagesStartAsCloseToTheHeaderAsTheHomePage(int width) {
        openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
        // On a phone the lists have the row of board names there: the form pages are as close as each other.
        page.navigate(width < 1024 ? "/login" : "/");
        var gap = spaceUnderTheHeader(width < 1024 ? "main > :first-child" : "#site-columns");
        for (var path : new String[]{"/register", "/login"}) {
            page.navigate(path);
            assertThat(spaceUnderTheHeader("main > :first-child")).as(path).isCloseTo(gap, within(1.0));
        }
    }

    /** No frame around the form: on a phone the boxes are as wide as the page, from the logo's side to the icon's. */
    @ParameterizedTest
    @ValueSource(strings = {"/login", "/register"})
    void onAPhoneTheFormHasNoFrameAndUsesTheWholeWidth(String path) {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate(path);
        assertThat(page.locator("main > :first-child")).hasCSS("box-shadow", "none");
        var box = page.locator("#username").boundingBox();
        assertThat(box.x).isCloseTo(16, within(1.0));
        assertThat(box.width).isCloseTo(360 - 2 * 16, within(1.0));
    }

    /**
     * The login page is short enough for the button to stay above a phone's keyboard, and a box's name stands in the box:
     * in the place of the text while it is empty, above the text once the cursor or some text is in it.
     */
    @Test
    void onAPhoneTheLoginButtonStaysAboveTheKeyboardAndTheNamesStandInTheBoxes() {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate("/login");
        var name = page.locator("label[for=username]");
        assertThat(name).hasCSS("top", "19px");
        page.locator("#username").tap();
        assertThat(name).hasCSS("top", "6px");
        page.keyboard().type("hong");
        page.locator("#password").tap();
        assertThat(name).hasCSS("top", "6px");
        assertThat(name).hasCSS("font-size", "12px");
        screenshot("mobile-login");

        var button = page.locator("#sign-in button[type=submit]").boundingBox();
        // What a 360px wide Galaxy leaves between its address bar and its keyboard.
        assertThat(button.y + button.height).isLessThan(344);
        expectNoSidewaysScroll(page.url());
    }

    /** The cursor waits in the box to fill in, on a PC only: on a phone it would open the keyboard over the form. */
    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void afterAWrongPasswordOnlyThePasswordIsTypedAgain(String screen) {
        boolean desktop = screen.equals("desktop");
        openPage(desktop ? new Browser.NewContextOptions().setViewportSize(1215, 640)
                : new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        var username = "browser-typo-" + screen;
        members().member(username, PASSWORD, "오타" + screen);
        page.navigate("/login");
        expectTheCursorIn(desktop ? "username" : "");
        page.locator("#username").fill(username);
        page.locator("#keep-signed-in input").check();
        page.locator("#password").fill("Wr0ng!pass");
        page.locator("#content button[type=submit]").click();
        page.waitForURL("**/login?error=true");
        assertThat(page.locator("#username")).hasValue(username);
        assertThat(page.locator("#keep-signed-in input")).isChecked();
        assertThat(page.locator("#password")).hasValue("");
        expectTheCursorIn(desktop ? "password" : "");
        screenshot(screen + "-login-typo");

        // Kept for the next try only: the page opened anew is empty.
        page.navigate("/");
        page.navigate("/login");
        assertThat(page.locator("#username")).hasValue("");
        assertThat(page.locator("#keep-signed-in input")).not().isChecked();
    }

    private void expectTheCursorIn(String id) {
        assertThat(page.evaluate("document.activeElement.id")).isEqualTo(id);
    }

    private double spaceUnderTheHeader(String selector) {
        var header = page.locator("#site-header").boundingBox();
        return page.locator(selector).boundingBox().y - header.y - header.height;
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aMemberSignsUpEditsTheProfileAndWithdraws(String screen) {
        boolean mobile = screen.equals("mobile");
        openPage(mobile
                ? new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true)
                : new Browser.NewContextOptions().setViewportSize(1280, 800));
        var username = "browser-self-" + screen;

        page.navigate("/login");
        page.locator("a[href='/register']").click();
        page.waitForURL("**/register");
        expectFitsTheScreen(screen + "-register");
        page.locator("#username").fill(username);
        page.locator("#password").fill(PASSWORD);
        // The eye button shows what was typed and hides it again (site setting login.password_reveal).
        var reveal = page.locator("#password + button.password-reveal-button");
        assertThat(reveal).hasAttribute("aria-label", "비밀번호 보기");
        reveal.click();
        assertThat(page.locator("#password")).hasAttribute("type", "text");
        assertThat(reveal).hasAttribute("aria-pressed", "true");
        reveal.click();
        assertThat(page.locator("#password")).hasAttribute("type", "password");
        page.locator("#passwordConfirm").fill("Mismatch!9x");
        page.locator("#nickname").fill(username + "-nick");
        page.locator("#email").fill(username + "@example.com");
        // "보기" opens the document in a popup on the same page, closed with its button or Esc.
        var registerUrl = page.url();
        page.locator("a[data-policy-dialog='policy-dialog-terms']").click();
        var terms = page.locator("#policy-dialog-terms");
        assertThat(terms).isVisible();
        assertThat(terms.locator("h2")).hasText("이용약관");
        assertThat(page).hasURL(registerUrl);
        screenshot(screen + "-register-terms");
        terms.locator(".border-t button[data-close]").click();
        assertThat(terms).isHidden();
        page.locator("a[data-policy-dialog='policy-dialog-privacy']").click();
        assertThat(page.locator("#policy-dialog-privacy")).isVisible();
        page.keyboard().press("Escape");
        assertThat(page.locator("#policy-dialog-privacy")).isHidden();
        // "전체 동의" checks both required agreements and follows them.
        page.locator("#agreeAll").check();
        assertThat(page.locator("#agreeTerms")).isChecked();
        assertThat(page.locator("#agreeCollection")).isChecked();
        page.locator("#agreeCollection").uncheck();
        assertThat(page.locator("#agreeAll")).not().isChecked();
        page.locator("#agreeCollection").check();
        assertThat(page.locator("#agreeAll")).isChecked();
        page.locator("#content button[type=submit]").click();
        assertThat(page.locator("#passwordConfirm-error")).hasText("비밀번호 확인이 일치하지 않습니다.");
        screenshot(screen + "-register-error");

        // Password fields are not filled back in after an error.
        page.locator("#password").fill(PASSWORD);
        page.locator("#passwordConfirm").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL("**/login?registered");
        assertThat(page.locator(".login-notice")).containsText("회원가입이 완료되었습니다.");

        page.locator("#username").fill(username);
        page.locator("#password").fill(PASSWORD);
        page.locator("#content button[type=submit]").click();
        // Members land on the home page, whose sidebar card leads to their own page.
        page.waitForURL(url -> url.endsWith(":" + port + "/"));
        if (!mobile) {
            openProfileCard(page);
        }
        assertThat(page.locator("#profile-card .profile-nickname")).hasText(username + "-nick");
        expectTheNicknameBeforeTheLevel();
        // The header has no account links (they would repeat the sidebar card); a phone has them on the bar at its foot.
        assertThat(page.locator("#site-header a[href='/my'], #site-header form[action='/logout']")).hasCount(0);
        var my = page.locator((mobile ? "#phone-bar" : "#profile-card") + " a[href='/my']");
        assertThat(my).isInViewport();
        my.click();
        page.waitForURL("**/my");
        // 마이페이지 has the member's posts, comments, scraps and account together.
        assertThat(page.locator("#my-articles")).containsText("쓴 글이 없습니다.");
        assertThat(page.locator("#my-info .my-who-name")).hasText(username + "-nick");
        expectFitsTheScreen(screen + "-my");
        // The latest sign-in leads to the full list of 90 days.
        if (mobile) {
            page.locator("#my-info-link").click(); // Its first page tells only who the member is.
            page.waitForURL("**/my/profile");
        }
        page.locator("#my-sign-ins-link").click();
        page.waitForURL("**/my/sign-ins");
        assertThat(page.locator("#sign-in-list .sign-in").first()).isVisible();
        assertThat(page.locator("#devices .device-here")).hasText("지금 이 기기");
        expectFitsTheScreen(screen + "-sign-ins");

        // 내 글·내 댓글·스크랩 from the words over each page; a new member has none.
        page.locator("#my-articles-link").click();
        page.waitForURL("**/my/articles");
        assertThat(page.locator(".activity-empty")).hasText("쓴 글이 없습니다.");
        page.locator("#my-comments-link").click();
        page.waitForURL("**/my/comments");
        assertThat(page.locator(".activity-empty")).hasText("쓴 댓글이 없습니다.");
        expectFitsTheScreen(screen + "-my-comments");
        page.locator("#my-scraps-link").click();
        page.waitForURL("**/my/scraps");
        assertThat(page.locator(".activity-empty")).hasText("스크랩한 글이 없습니다.");

        // 내 정보 changes a thing in its row. The nickname is saved at once; the first change of the
        // others asks for the password next to it, and a wrong one keeps what was typed.
        page.locator("#my-info-link").click();
        page.waitForURL("**/my/profile");
        expectFitsTheScreen(screen + "-profile");
        page.locator("#row-nickname > summary").click();
        page.locator("#nickname").fill(username + "-new");
        assertThat(page.locator("#row-nickname input[type=password]")).hasCount(0);
        expectFitsTheScreen(screen + "-nickname");
        page.locator("#save-nickname").click();
        page.waitForURL("**/my/profile?saved");
        assertThat(page.locator("#info-notice")).hasText("저장했습니다.");
        assertThat(page.locator("#row-nickname .my-fact-now")).hasText(username + "-new");
        page.locator("#row-email > summary").click();
        page.locator("#email").fill(username + "-new@example.com");
        page.locator("#email-password").fill(NEW_PASSWORD);
        expectFitsTheScreen(screen + "-email");
        page.locator("#save-email").click();
        assertThat(page.locator("#currentPassword-error")).hasText("비밀번호가 올바르지 않습니다.");
        assertThat(page.locator("#email")).hasValue(username + "-new@example.com");
        assertThat(page.locator("#email-password")).isFocused();
        expectFitsTheScreen(screen + "-email-refused");
        page.locator("#email-password").fill(PASSWORD);
        page.locator("#save-email").click();
        page.waitForURL("**/my/profile?saved");
        assertThat(page.locator("#row-email .my-fact-now")).containsText(username + "-new@example.com");

        // 마이페이지 leads to 내 정보 by the member's name, and the confirmation just made still holds: no box for the password now.
        page.locator("#my-home-link").click();
        page.waitForURL("**/my");
        page.locator("#my-account-link").click();
        page.waitForURL("**/my/profile");
        page.locator("#row-password > summary").click();
        assertThat(page.locator("#newPassword")).isFocused();
        assertThat(page.locator("input[name=currentPassword]")).hasCount(0);
        page.locator("#newPassword").fill(NEW_PASSWORD);
        page.locator("#newPasswordConfirm").fill(NEW_PASSWORD);
        expectFitsTheScreen(screen + "-password");
        page.locator("#save-password").click();
        page.waitForURL("**/my/profile?saved");

        // 회원 탈퇴 is a link at the foot of 내 정보 and asks for the password itself.
        page.locator("#withdraw-link").click();
        page.waitForURL("**/my/withdraw");
        page.locator("#withdraw-cancel").click();
        page.waitForURL("**/my/profile");
        page.locator("#withdraw-link").click();
        page.waitForURL("**/my/withdraw");
        page.locator("#password").fill(PASSWORD);
        page.locator("#withdraw-confirm").click();
        // The old password no longer works: the page shows the error.
        assertThat(page.locator("#password-error")).hasText("비밀번호가 올바르지 않습니다.");
        screenshot(screen + "-withdraw-error");
        expectFitsTheScreen(screen + "-withdraw");

        page.locator("#password").fill(NEW_PASSWORD);
        page.locator("#withdraw-confirm").click();
        page.waitForURL("**/login?withdrawn");
        assertThat(page.locator(".login-notice")).containsText("회원 탈퇴가 처리되었습니다.");
        assertThat(userRepository.findByUsername(username).orElseThrow().getStatus()).isEqualTo(MemberStatus.WITHDRAWN);

        page.navigate("/my/profile");
        page.waitForURL("**/login?next=*");
        page.locator("#username").fill(username);
        page.locator("#password").fill(NEW_PASSWORD);
        page.locator("#content button[type=submit]").click();
        page.waitForURL("**/login?error=true&next=*");
        assertThat(page.locator(".login-error")).isVisible();
    }

    /** On the profile card the nickname is as big as the text around it, and the level beside it is small and faint. */
    private void expectTheNicknameBeforeTheLevel() {
        var nickname = page.locator("#profile-card .profile-nickname");
        var level = page.locator("#profile-card .level-mark");
        assertThat(level).containsText("Lv 2");
        assertThat(style(nickname, "fontSize")).isEqualTo(style(page.locator("#profile-card .profile-username"), "fontSize"));
        assertThat(style(level, "fontSize")).isNotEqualTo(style(nickname, "fontSize"));
        assertThat(style(level, "color")).isNotEqualTo(style(nickname, "color"));
    }

    /**
     * No sideways scrolling, and every visible input and button of the page's forms is at least 44px tall on phones
     * (touch target) and 36px on a desktop, where a pointer is used and the controls are lower (site.css); for a
     * checkbox that is its label, which is what a finger taps. The desktop header's menu links are
     * smaller on purpose; on phones the header has the 44px hamburger.
     */
    private void expectFitsTheScreen(String name) {
        screenshot(name);
        expectNoSidewaysScroll(name);
        var controls = page.locator("main input:visible:not([type=hidden]):not([type=checkbox]), "
                + "main label:has(input[type=checkbox]):visible, main button:visible");
        for (int i = 0; i < controls.count(); i++) {
            var box = controls.nth(i).boundingBox();
            assertThat(box.height).as(name + ": height of control " + i).isGreaterThanOrEqualTo(name.startsWith("desktop") ? 36 : 44);
        }
    }
}
