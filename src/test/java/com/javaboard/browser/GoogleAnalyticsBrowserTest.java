package com.javaboard.browser;

import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.FakeAnalyticsServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/** Connecting the Google Analytics screen by the steps on it, against a stand-in for Google, and its numbers on a phone. */
@BrowserTest
class GoogleAnalyticsBrowserTest extends AdminBrowserTestSupport {

    private static final FakeAnalyticsServer GOOGLE = new FakeAnalyticsServer();

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        GOOGLE.register(registry);
    }

    @AfterAll
    static void stop() {
        GOOGLE.stop();
    }

    /** Opens the screen without a connection, leaves for Google (which allows at once) and comes back to the list. */
    private void connect() {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, "");
        jdbcTemplate.update("DELETE FROM google_analytics_connections");
        page.navigate("/admin/google-analytics");
        screenshot("google-analytics-connect");
        page.locator("#connect").click();
        assertThat(page.locator("#step-connect .account")).hasText(FakeAnalyticsServer.EMAIL);
    }

    @Test
    void anAccountIsConnectedAPropertyPickedAndTheConnectionEnded() {
        page.setViewportSize(1360, 900);
        connect();
        page.locator("#property-form button").click();
        assertThat(page.locator("#property-errors")).containsText("볼 사이트를 고르세요");
        page.getByText("개인 블로그").click();
        page.locator("#property-form button").click();
        assertThat(page.locator("#property-errors")).containsText("이 속성을 볼 권한이 없습니다");
        screenshot("google-analytics-setup");

        page.locator("#property-form input[value='" + FakeAnalyticsServer.PROPERTY + "']").check();
        page.locator("#property-form button").click();
        assertThat(page.locator("#visitors")).containsText("24,000");
        screenshot("google-analytics");
        page.locator(".period").getByText("7일").click();
        assertThat(page.locator("#days-title")).containsText("지난 7일");
        assertThat(page.locator(".period[aria-current]")).hasText("7일");

        // From the list opened by "다른 사이트 보기" the numbers come back, not the list again.
        page.getByText("다른 사이트 보기").click();
        page.locator("#property-form button").click();
        assertThat(page.locator("#visitors")).containsText("24,000");

        page.locator("#connection .disconnect").click();
        page.locator(".ask-box button").getByText("확인").click();
        assertThat(page.locator("#connect")).isVisible();
        assertThat(page.locator("#step-property")).hasCount(0);
    }

    @Test
    void theNumbersFitAPhone() {
        page.setViewportSize(390, 844);
        connect();
        expectNoSidewaysScroll("google-analytics-setup-phone");
        screenshot("google-analytics-setup-phone");
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, FakeAnalyticsServer.PROPERTY);
        page.navigate("/admin/google-analytics");
        assertThat(page.locator("#busiest")).containsText("수요일 21시");
        assertThat(page.getByText("평균 머문 시간")).isHidden();
        expectNoSidewaysScroll("google-analytics-phone");
        screenshot("google-analytics-phone");
    }
}
