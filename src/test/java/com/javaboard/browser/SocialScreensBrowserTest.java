package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.javaboard.support.FakeSocialServer;
import com.jayway.jsonpath.JsonPath;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.AriaRole;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The SNS buttons in headless Chromium with the four providers configured ({@link FakeSocialServer}): their place and
 * size on the login page (phone), the sidebar card leading there without SNS buttons of its own (desktop), a
 * whole Naver sign-up clicked through to the member's page, and a sign-in the member app started coming back to it.
 * Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class SocialScreensBrowserTest extends BrowserTestSupport {

    private static final FakeSocialServer PROVIDERS = FakeSocialServer.shared();

    @DynamicPropertySource
    static void providers(DynamicPropertyRegistry registry) {
        PROVIDERS.register(registry);
    }

    @Test
    void onAPhoneTheLoginPageShowsTheFourProvidersBelowTheFormInTouchSize() {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate("/login");
        screenshot("login-social-mobile");

        var buttons = page.locator(".social-login a.social-button");
        assertThat(buttons).hasCount(4);
        assertThat(page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("네이버로 로그인"))).isVisible();
        var form = page.locator("form[action='/login']").boundingBox();
        for (int i = 0; i < 4; i++) {
            var box = buttons.nth(i).boundingBox();
            assertThat(box.y).as("below the username form").isGreaterThan(form.y + form.height);
            assertThat(box.height).as("touch target").isGreaterThanOrEqualTo(44);
            assertThat(box.y).as("one row of icons").isEqualTo(buttons.nth(0).boundingBox().y);
        }
        assertThat(buttons.nth(0)).hasCSS("background-color", "rgb(3, 199, 90)");
        assertThat(buttons.nth(1)).hasCSS("background-color", "rgb(254, 229, 0)");
        assertThat(buttons.nth(3)).hasCSS("background-color", "rgb(0, 0, 0)");
        expectNoSidewaysScroll(page.url());
    }

    @Test
    void onADesktopTheSidebarCardHasOnlyTheLoginButtonWhichLeadsToTheProviders() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        screenshot("home-social-desktop");

        assertThat(page.locator("#login-card .social-button")).hasCount(0);
        var login = page.locator("#login-card a[href='/login']");
        assertThat(login).hasText("로그인");
        login.click();
        page.waitForURL("**/login?next=*");
        assertThat(page.locator(".social-login a.social-button")).hasCount(4);
    }

    @Test
    void theKeepSignedInBoxGoesAlongWithTheSnsButtons() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/login");
        var naver = page.locator("a.social-naver");
        assertThat(naver).hasAttribute("href", "/oauth2/authorization/naver");
        page.locator("#keep-signed-in input").check();
        assertThat(naver).hasAttribute("href", "/oauth2/authorization/naver?keep=true");
        page.locator("#keep-signed-in input").uncheck();
        assertThat(naver).hasAttribute("href", "/oauth2/authorization/naver");
    }

    @Test
    void theSignUpPagePutsTheProvidersAboveTheFormSideBySideOnADesktop() {
        openPage(new Browser.NewContextOptions().setViewportSize(1215, 640));
        page.navigate("/register");
        screenshot("register-social-desktop");

        var buttons = page.locator(".social-login a.social-button");
        assertThat(buttons).hasCount(4);
        var first = buttons.nth(0).boundingBox();
        var last = buttons.nth(3).boundingBox();
        assertThat(last.y).as("one line").isCloseTo(first.y, within(1.0));
        assertThat(first.x).as("lined up with the inputs").isCloseTo(page.locator("#username").boundingBox().x, within(1.0));
        assertThat(first.y + first.height).as("above the form").isLessThan(page.locator("#username").boundingBox().y);
        expectNoSidewaysScroll(page.url());

        page.setViewportSize(360, 740);
        assertThat(buttons.nth(3).boundingBox().y).as("one line on a phone too").isCloseTo(buttons.nth(0).boundingBox().y, within(1.0));
        assertThat(page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("카카오로 가입"))).isVisible();
        assertThat(page.getByText("카카오로 가입")).isHidden();
        assertThat(buttons.nth(0).boundingBox().height).as("touch target").isGreaterThanOrEqualTo(44);
        expectNoSidewaysScroll(page.url());
    }

    /** One provider does not stretch over the line (사용자 결정 2027-01-01). */
    @Test
    void aSignUpButtonKeepsItsWidthInTheMiddleHoweverFewProvidersThereAre() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 720));
        page.navigate("/register");
        var wide = page.locator(".social-list .social-button").first().boundingBox().width;
        page.setViewportSize(360, 740);
        var narrow = page.locator(".social-list .social-button").first().boundingBox().width;
        try {
            for (var provider : List.of("kakao", "google", "apple")) {
                siteSettings().set("social." + provider + ".enabled", "false");
            }
            page.navigate("/register");
            expectOneButtonInTheMiddle(narrow);
            assertThat(page.locator(".social-list .social-button").boundingBox().height).as("touch target").isGreaterThanOrEqualTo(44);
            page.setViewportSize(1280, 720);
            expectOneButtonInTheMiddle(wide);
            screenshot("register-one-provider-desktop");
        } finally {
            for (var provider : List.of("kakao", "google", "apple")) {
                siteSettings().set("social." + provider + ".enabled", "true");
            }
        }
    }

    private void expectOneButtonInTheMiddle(double width) {
        var buttons = page.locator(".social-list .social-button");
        assertThat(buttons).hasCount(1);
        var button = buttons.boundingBox();
        assertThat(button.width).as("as wide as one of four").isCloseTo(width, within(1.0));
        var or = page.getByText("또는", new Page.GetByTextOptions().setExact(true)).boundingBox();
        assertThat(button.x + button.width / 2).as("over the word between").isCloseTo(or.x + or.width / 2, within(1.5));
    }

    @Test
    void theSignUpPageFitsALaptopWithTheProvidersAndTheMarketingConsent() {
        siteSettings().set("policy.marketing.enabled", "true");
        try {
            openPage(new Browser.NewContextOptions().setViewportSize(1215, 640));
            page.navigate("/register");
            var ways = page.locator("#marketing-channels");
            assertThat(ways).isHidden();
            expectTheButtonShows();
            page.locator("#consent-marketing").check();
            assertThat(ways).isVisible();
            expectTheButtonShows();
            screenshot("register-laptop-marketing");
            page.locator("#consent-marketing").uncheck();
            assertThat(ways).isHidden();
            // "전체 동의" ticks the ways too, so they show.
            page.locator("#agreeAll").check();
            assertThat(ways).isVisible();
            assertThat(ways.locator("input[type=checkbox]").first()).isChecked();
        } finally {
            siteSettings().set("policy.marketing.enabled", "false");
        }
    }

    private void expectTheButtonShows() {
        var button = page.locator("form.form-rows > button[type=submit]").boundingBox();
        assertThat(button.y + button.height).as("the button shows without scrolling").isLessThanOrEqualTo(640);
        assertThat(button.height).isGreaterThanOrEqualTo(36);
    }

    @Test
    void aNaverSignUpClickedThroughAgreesAndEndsOnTheHomePageAndShowsTheLinkOnTheMembersPage() {
        PROVIDERS.nextUser("naver", new FakeSocialServer.User("naver-browser-1", "naver.browser@example.com", "브라우저회원"));
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate("/login");
        page.locator(".social-login a[href='/oauth2/authorization/naver']").click();
        // The sign-up page shows what Naver shared and asks for the required agreements.
        page.waitForURL("**/register/social");
        assertThat(page.locator("#email")).hasValue("naver.browser@example.com");
        expectNoSidewaysScroll(page.url());
        screenshot("register-social-mobile");
        page.locator("#agreeAll").check();
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("가입하기")).click();
        page.waitForURL("**/");

        page.locator("#phone-bar a[href='/my']").click();
        page.waitForURL("**/my");
        assertThat(page.locator("#my-info .my-who-name")).hasText("브라우저회원");
        // The words that lead to the member's pages are in one line under the page's name, also on a small phone.
        assertThat(page.locator("#my-home-link")).hasAttribute("aria-current", "page");
        double firstTop = page.locator("#my-articles-link").boundingBox().y;
        for (var word : List.of("articles", "comments", "scraps", "info")) {
            assertThat(page.locator("#my-" + word + "-link")).isVisible();
            assertThat(page.locator("#my-" + word + "-link").boundingBox().y).as(word).isCloseTo(firstTop, within(1.0));
        }
        expectNoSidewaysScroll(page.url());
        screenshot("my-home-social-mobile");

        // Changing the account asks a member without a password to sign in with Naver again, before the row opens; the button
        // passes through a page of the site, because a form may not redirect to another site (CSP form-action).
        page.locator("#my-info-link").click();
        page.waitForURL("**/my/profile");
        page.locator("#social-naver a").click();
        page.waitForURL("**/my/profile?edit=social");
        PROVIDERS.nextUser("naver", new FakeSocialServer.User("naver-browser-1", "naver.browser@example.com", "브라우저회원"));
        page.locator("#reauth-naver").click();
        assertThat(page.locator("#social-naver button")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(15_000));
        // The address the provider shared is kept masked (Masked.email).
        assertThat(page.locator("#social-naver")).containsText("@example.com");
        assertThat(page.locator("#social-naver button.social-unlink")).isVisible();
        assertThat(page.locator("#social-kakao button.social-link")).isVisible();
        // A box of its own right under 프로필 (user decision 2027-01-01), in view although it is not at the top.
        assertThat(page.locator("#my-social-title")).hasText("SNS 연동");
        assertThat(page.locator("#my-account .my-sns")).hasCount(0);
        assertThat(page.locator("#social-kakao")).isInViewport();
        expectNoSidewaysScroll(page.url());
        screenshot("my-social-mobile");

        // Linking another SNS account goes the same way and comes back with it linked.
        PROVIDERS.nextUser("kakao", new FakeSocialServer.User("4004", "kakao.browser@example.com", "브라우저회원"));
        page.locator("#social-kakao button.social-link").click();
        assertThat(page.locator("#social-kakao button.social-unlink")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(15_000));
        assertThat(page.locator("#info-notice")).hasText("SNS 계정을 연동했습니다.");
    }

    /** The app's own screens ask the rest: a page of the site in between could not lead to the app (CSP form-action). */
    @Test
    void anSnsSignInTheAppStartedLeavesForTheAppStraightFromTheProvider() {
        PROVIDERS.nextUser("naver", new FakeSocialServer.User("naver-browser-app", "naver.app@example.com", "앱브라우저"));
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        var app = page.waitForRequest(request -> request.url().startsWith("javaboard://"),
                () -> assertThatThrownBy(() -> page.navigate("/app/social/naver?challenge=" + "c".repeat(43)))
                        .as("no app here to open").hasMessageContaining("ERR_ABORTED"));
        assertThat(app.url()).startsWith("javaboard://auth?signup=");
    }

    /** The look of the login page, chosen from drawings (사용자 결정 2027-01-01). */
    @Test
    void theSnsSignUpPageLooksLikeTheLoginPageAndAMembersAccountIsToldBeforeSigningIn() {
        var google = new FakeSocialServer.User("google-browser-join", "join.browser@example.com", "화면가입회원");
        PROVIDERS.nextUser("google", google);
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate("/register");
        page.locator(".social-login a.social-google").click();
        page.waitForURL("**/register/social");
        assertThat(page.locator("h1")).containsText("구글 계정으로 가입");
        expectOneColumnWithTheButtonInSight(740);
        var nickname = page.locator("#nickname").boundingBox();
        assertThat(page.locator("#email").boundingBox().y).as("the two boxes are joined").isCloseTo(nickname.y + nickname.height, within(2.0));
        assertThat(page.locator("label[for='nickname']").boundingBox().y).as("the name stands in its box").isGreaterThan(nickname.y);
        // On a phone the notes wait behind the question mark; a PC shows them.
        var notes = page.locator("#join-notes");
        assertThat(notes).isHidden();
        page.locator("button[aria-controls='join-notes']").click();
        assertThat(notes).isVisible();
        assertThat(notes).containsText("아이디는 자동으로 만들어지며");
        expectNoSidewaysScroll(page.url());
        screenshot("join-social-notes-mobile");

        page.setViewportSize(1280, 720);
        page.navigate("/register/social");
        assertThat(notes).isVisible();
        assertThat(page.locator("button[aria-controls='join-notes']")).isHidden();
        expectOneColumnWithTheButtonInSight(720);
        screenshot("join-social-desktop");
        page.locator("#agreeAll").check();
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("가입하기")).click();
        page.waitForURL("**/");

        page.context().clearCookies();
        page.setViewportSize(360, 740);
        PROVIDERS.nextUser("google", google);
        page.navigate("/register");
        page.locator(".social-login a.social-google").click();
        page.waitForURL("**/register/social/member");
        assertThat(page.locator("h1")).containsText("이미 가입한 구글 계정입니다");
        assertThat(page.locator("#join-member")).containsText("화면가입회원");
        expectOneColumnWithTheButtonInSight(740);
        screenshot("join-member-mobile");
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("로그인하기")).click();
        page.waitForURL("**/");
        assertThat(page.locator("#phone-bar a[href='/my']")).isVisible();
    }

    private void expectOneColumnWithTheButtonInSight(int height) {
        var button = page.locator("main form > button[type=submit]").first().boundingBox();
        assertThat(button.y + button.height).as("the button shows without scrolling").isLessThanOrEqualTo(height - 60);
        assertThat(button.height).as("touch target").isGreaterThanOrEqualTo(44);
        assertThat(button.width).as("as narrow as the login page").isLessThanOrEqualTo(400);
        expectNoSidewaysScroll(page.url());
    }

    @Test
    void theAppsLinkPageNamesTheMemberAndGoesOnToTheProvider() throws Exception {
        appSignUp("applink-screen", "Member!pass1", "컴퓨터좋아", "applink-screen@example.com");
        String path = JsonPath.read(appCall("POST", "/api/v1/me/social/naver/link", appToken("applink-screen", "Member!pass1"),
                "{\"password\":\"Member!pass1\"}").body(), "$.path");
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate(path);
        assertThat(page.locator("#link-nickname")).hasText("컴퓨터좋아");
        expectNoSidewaysScroll(page.url());
        screenshot("app-social-link-mobile");
    }
}
