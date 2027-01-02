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
        assertThat(form.locator("[data-logo-picture=image] img")).isVisible();
        assertThat(form.locator("[data-logo-picture=phoneImage] img")).isHidden();
        assertThat(form.locator("[data-logo-picture=phoneImage] [data-logo-none]")).isVisible();
        assertThat(form.locator("[data-logo-picture=image] img").evaluate("picture => picture.clientHeight")).isEqualTo(40);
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
        assertThat(form.locator("[data-logo-picture=image] img")).isVisible();
        form.locator("input[name=startsDay]").fill("2099-01-01");
        page.locator("#logo-submit").click();
        expectSaved(form);
        assertThat(says).containsText("2099년 1월 1일(목)부터");
        form.locator("[data-close]").click();
        assertThat(rows).hasCount(2);
        screenshot("admin-site-logos");

        // A phone's own picture: picked, taken away again, and kept.
        rows.first().locator(".edit-logo").click();
        assertThat(form.locator("[data-logo-picture=image] img")).isVisible();
        var phone = form.locator("[data-logo-picture=phoneImage] img");
        form.locator("input[name=phoneImageUpload]").setInputFiles(new FilePayload("phone.png", "image/png", TestPictures.png(120, 60)));
        assertThat(phone).isVisible();
        assertThat(form.locator("[data-logo-picture=phoneImage] [data-logo-none]")).isHidden();
        form.locator("[data-logo-clear]").click();
        assertThat(phone).isHidden();
        assertThat(form.locator("[data-unsaved]")).hasText("");
        form.locator("input[name=phoneImageUpload]").setInputFiles(new FilePayload("phone.png", "image/png", TestPictures.png(120, 60)));
        assertThat(phone).isVisible();
        screenshot("admin-site-logo-phone");
        page.locator("#logo-submit").click();
        expectSaved(form);
        form.locator("[data-close]").click();
        // Closing loads the list again: until then the row is the one before.
        assertThat(rows.first().locator(".edit-logo[data-phone-image-url]")).hasCount(1);
        var pcPicture = rows.first().locator(".edit-logo").getAttribute("data-image-url");
        var phonePicture = rows.first().locator(".edit-logo").getAttribute("data-phone-image-url");

        // A wide one is drawn narrower on a phone instead of pushing the buttons out.
        for (int width : new int[]{1280, 360}) {
            context.close();
            openPage(new Browser.NewContextOptions().setViewportSize(width, 700));
            page.navigate("/");
            var logo = page.locator("header img[src^='/site-icons/']");
            assertThat(logo).isVisible();
            assertThat(page.evaluate("document.documentElement.scrollWidth <= window.innerWidth")).isEqualTo(true);
            assertThat((String) logo.evaluate("picture => picture.currentSrc")).endsWith(width < 640 ? phonePicture : pcPicture);
            assertThat((Integer) logo.evaluate("picture => picture.clientWidth")).isGreaterThan(60);
            screenshot("site-logo-" + width);
        }
    }

    /** The site's own logo gets a picture, is copied as a logo with days, and is the site's old one again without it. */
    @Test
    void theSitesOwnLogoIsChangedCopiedAndPutBack() {
        page.navigate("/admin/site-logos");
        var own = page.locator("#own-logo");
        assertThat(own.locator("button")).hasText(new String[]{"수정"});
        own.locator("#edit-own-logo").click();
        var form = page.locator("#own-logo-form");
        var pc = form.locator("[data-logo-picture=image]");
        assertThat(form).isVisible(); // It opens filled once the list was read again.
        assertThat(pc.locator("[data-logo-none]")).hasText("비워 두면 사이트의 원래 로고가 나옵니다.");
        form.locator("input[name=phoneImageUpload]").setInputFiles(new FilePayload("phone.png", "image/png", TestPictures.png(120, 60)));
        assertThat(form.locator("[data-logo-picture=phoneImage] img")).isVisible();
        page.locator("#own-logo-submit").click();
        assertThat(page.locator(".field-tip")).containsText("PC 그림도 올려 주세요.");
        form.locator("input[name=imageUpload]").setInputFiles(new FilePayload("logo.png", "image/png", TestPictures.png(600, 120)));
        assertThat(pc.locator("img")).isVisible();
        screenshot("admin-own-logo");
        page.keyboard().press("Escape");
        assertThat(page.locator(".ask-box")).containsText("저장하지 않고 닫을까요?");
        page.locator(".ask-box-no").click();
        page.locator("#own-logo-submit").click();
        expectSaved(form);
        form.locator("[data-close]").click();
        assertThat(own.locator("button")).hasText(new String[]{"수정", "복사"});
        assertThat(own.locator("img")).isVisible();
        screenshot("admin-own-logo-list");

        own.locator("#copy-own-logo").click();
        var copy = page.locator("#logo-form");
        assertThat(copy.locator("[data-logo-picture=image] img")).isVisible();
        assertThat(copy.locator("[data-logo-picture=phoneImage] img")).isVisible();
        assertThat(copy.locator("input[name=name]")).hasValue("");
        copy.locator("input[name=name]").fill("새해");
        copy.locator("input[name=startsDay]").fill("2099-01-01");
        page.locator("#logo-submit").click();
        expectSaved(copy);
        copy.locator("[data-close]").click();
        assertThat(page.locator("tr.logo-row")).hasCount(1);
        assertThat(own.locator("button")).hasCount(2);

        own.locator("#edit-own-logo").click();
        pc.locator("[data-logo-clear]").click();
        form.locator("[data-logo-picture=phoneImage] [data-logo-clear]").click();
        // Another tab took the phone's picture away meanwhile: not saved over, until the dialog is opened again.
        jdbcTemplate.update("UPDATE site_logos SET phone_image_file = NULL WHERE is_own = TRUE");
        page.locator("#own-logo-submit").click();
        assertThat(page.locator("#own-logo-errors")).containsText("그사이 다른 창에서 값이 바뀌어 저장하지 않았습니다.");
        page.navigate("/admin/site-logos");
        expectTheBrowserAsked();
        own.locator("#edit-own-logo").click();
        pc.locator("[data-logo-clear]").click();
        page.locator("#own-logo-submit").click();
        expectSaved(form);
        form.locator("[data-close]").click();
        assertThat(own.locator("button")).hasText(new String[]{"수정"});
        assertThat(page.locator("tr.logo-row")).hasCount(1);
    }
}
