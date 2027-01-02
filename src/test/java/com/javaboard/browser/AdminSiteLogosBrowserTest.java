package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** 로고 관리: a logo is uploaded with its days, seen as the header draws it, copied for other days, and shown on the site. */
@BrowserTest
class AdminSiteLogosBrowserTest extends AdminBrowserTestSupport {

    @AfterEach
    void removeLogos() {
        jdbcTemplate.update("DELETE FROM site_logos");
    }

    @Test
    void aLogoIsBookedCopiedAndShownInTheHeader() {
        page.navigate("/admin/site-logos");
        page.locator("#open-create").click();
        var form = page.locator("#logo-form");
        var says = form.locator("[data-says]");
        assertThat(says).containsText("저장하면 지금부터 끌 때까지 계속 이 로고가 나옵니다.");
        page.locator("#logo-submit").click();
        assertThat(page.locator(".field-tip")).hasText("적어 주세요.");
        assertThat(form.locator(".admin-invalid")).hasCount(2);

        form.locator("input[name=name]").fill("설날");
        form.locator("input[name=imageUpload]").setInputFiles(new FilePayload("logo.png", "image/png", TestPictures.png(1800, 200)));
        assertThat(form.locator("#logo-preview")).isVisible();
        assertThat(form.locator("#logo-preview-phone")).isVisible();
        assertThat(form.locator("#logo-preview").evaluate("picture => picture.clientHeight")).isEqualTo(40);
        screenshot("admin-site-logo");
        page.locator("#logo-submit").click();
        assertThat(says).hasText("지금부터 끌 때까지 계속 이 로고가 나옵니다.");
        form.locator("[data-close]").click();
        var rows = page.locator("tr.logo-row");
        assertThat(rows).hasCount(1);
        assertThat(rows.first().locator(".showing-status")).hasText("게시 중");

        // The same logo for other days.
        rows.first().locator(".copy-logo").click();
        assertThat(form.locator("input[name=name]")).hasValue("설날");
        assertThat(form.locator("#logo-preview")).isVisible();
        form.locator("input[name=startsDay]").fill("2099-01-01");
        page.locator("#logo-submit").click();
        expectSaved(form);
        assertThat(says).containsText("2099년 1월 1일(목)부터");
        form.locator("[data-close]").click();
        assertThat(rows).hasCount(2);
        screenshot("admin-site-logos");

        // A wide one is drawn narrower on a phone instead of pushing the buttons out.
        for (int width : new int[]{1280, 360}) {
            context.close();
            openPage(new Browser.NewContextOptions().setViewportSize(width, 700));
            page.navigate("/");
            var logo = page.locator("header img[src^='/site-icons/']");
            assertThat(logo).isVisible();
            assertThat(page.evaluate("document.documentElement.scrollWidth <= window.innerWidth")).isEqualTo(true);
            assertThat((Integer) logo.evaluate("picture => picture.clientWidth")).isGreaterThan(60);
            screenshot("site-logo-" + width);
        }
    }
}
