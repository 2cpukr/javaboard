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
        registry.add("javaboard.analytics.google.credentials-file", () -> GOOGLE.credentials().toString());
        registry.add("javaboard.analytics.google.api-base", GOOGLE::baseUrl);
    }

    @AfterAll
    static void stop() {
        GOOGLE.stop();
    }

    @Test
    void aRefusedPropertyIsExplainedAndTheRightOneOpensTheNumbers() {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, "");
        page.setViewportSize(1360, 900);
        page.navigate("/admin/google-analytics");
        var id = page.locator("#property-id");
        id.fill("555555555");
        page.locator("#property-form button").click();
        assertThat(page.locator("#property-errors")).containsText("이 속성을 볼 권한이 없습니다");
        assertThat(id).hasValue("555555555");
        screenshot("google-analytics-setup");

        id.fill(FakeAnalyticsServer.PROPERTY);
        page.locator("#property-form button").click();
        assertThat(page.locator("#visitors")).containsText("24,000");
        screenshot("google-analytics");
        page.locator(".period").getByText("7일").click();
        assertThat(page.locator("#days-title")).containsText("지난 7일");
        assertThat(page.locator(".period[aria-current]")).hasText("7일");
    }

    @Test
    void theNumbersFitAPhone() {
        siteSettings().set(SiteAnalytics.PROPERTY_KEY, FakeAnalyticsServer.PROPERTY);
        page.setViewportSize(390, 844);
        page.navigate("/admin/google-analytics");
        assertThat(page.locator("#busiest")).containsText("수요일 21시");
        assertThat(page.getByText("평균 머문 시간")).isHidden();
        expectNoSidewaysScroll("google-analytics-phone");
        screenshot("google-analytics-phone");
    }
}
