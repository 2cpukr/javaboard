package com.javaboard.browser;

import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** "해제" of an SNS in the member dialog: what it offers, and the mail with which the member connects their new account. */
@BrowserTest
@WithRecordedMail
class SocialConnectBrowserTest extends AdminBrowserTestSupport {

    private static final FakeSocialServer PROVIDERS = FakeSocialServer.shared();

    @Autowired
    private UserOAuthAccountRepository links;

    @DynamicPropertySource
    static void providers(DynamicPropertyRegistry registry) {
        PROVIDERS.register(registry);
    }

    private Locator dialogOf(Long id) {
        page.navigate("/admin/members");
        page.locator("tr.member-row[data-id='" + id + "'] .edit-info").click();
        var info = page.locator("#info-dialog");
        assertThat(info.locator("#info-social-list li")).hasCount(4);
        return info;
    }

    private void sendFrom(Locator button, String email) {
        button.click();
        page.locator(".ask-box input[name=email]").fill(email);
        page.locator(".ask-box .ask-box-yes").click();
    }

    @Test
    void unlinkOffersTheMailWhoseLinkConnectsTheNewAccountAndSignsIn() {
        RecordingMail.clear();
        var member = members().member("browser-sns-mail", null, "새네이버로온이");
        links.save(new UserOAuthAccount(member, "naver", "browser-sns-mail-old", "ol***@naver.com"));
        var info = dialogOf(member.getId());
        var unlink = info.locator(".social-unlink[data-provider=naver]");
        var choice = info.locator(".social-choice");
        assertThat(info.locator(".social-mail")).hasCount(0);

        unlink.click();
        assertThat(choice.locator("button")).hasText(new String[] {"연결 메일 보내기", "연결 삭제"});
        page.keyboard().press("Escape");
        assertThat(choice).hasCount(0);
        assertThat(unlink).isFocused();
        assertThat(info).isVisible();
        unlink.click();
        info.locator("#info-title").click();
        assertThat(choice).hasCount(0);
        assertThat(links.findUserId("naver", "browser-sns-mail-old")).as("nothing ended yet").isPresent();

        unlink.click();
        screenshot("admin-member-sns-choice");
        sendFrom(choice.locator(".social-mail"), "wrong@example.com");
        assertThat(info.locator(".social-mail-sent")).containsText("w****@example.com에 연결 메일 보냄");
        info.locator(".social-mail-cancel").click();
        assertThat(info.locator(".social-mail-sent")).hasCount(0);

        unlink.click();
        sendFrom(choice.locator(".social-mail"), "browser-sns-new@example.com");
        assertThat(info.locator(".social-mail-sent")).isVisible();
        assertThat(unlink).isVisible();
        screenshot("admin-member-sns-mail-sent");

        PROVIDERS.nextUser("naver", new FakeSocialServer.User("browser-sns-mail-new", null, "새"));
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate(RecordingMail.path(RecordingMail.to("browser-sns-new@example.com")));
        assertThat(page.locator("#connect-member")).containsText("새네이버로온이");
        screenshot("connect-sns-mobile");
        expectNoSidewaysScroll(page.url());
        page.locator("button.social-naver").click();
        page.waitForURL("**/my/profile?linked");
        assertThat(links.findUserId("naver", "browser-sns-mail-new")).contains(member.getId());
        assertThat(links.findUserId("naver", "browser-sns-mail-old")).isEmpty();
    }

    @Test
    void aMemberWithNoWayInGetsTheMailFromAnySns() {
        var member = members().member("browser-sns-none", null, "연결없는이");
        links.save(new UserOAuthAccount(member, "naver", "browser-sns-none-old", null));
        var info = dialogOf(member.getId());
        info.locator(".social-unlink").click();
        info.locator(".social-delete").click();
        assertThat(page.locator("#ask-box-text")).containsText("네이버 연동을 해제할까요?");
        page.locator(".ask-box .ask-box-yes").click();
        assertThat(info.locator(".social-mail")).hasCount(4);
        assertThat(links.findUserId("naver", "browser-sns-none-old")).isEmpty();

        sendFrom(info.locator(".social-mail[data-provider=kakao]"), "browser-sns-none@example.com");
        assertThat(info.locator("li:has(.social-mail[data-provider=kakao]) .social-mail-sent")).isVisible();
    }
}
