package com.javaboard.browser;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.service.collection.site.SiteCollectionFirstPage;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.nio.file.Path;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * 사이트 모음 in headless Chromium: a super administrator makes one for a member and makes it the first page, the member picks
 * posts, dresses and opens it, an author takes a post down, and a visitor looks at it on a desktop and a phone. Nothing is
 * refused by the page's security policy and nothing scrolls sideways. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class SiteCollectionBrowserTest extends CollectionBrowserTestSupport {

    private static final String PASSWORD = "Br0wser!site";

    @BeforeAll
    void seed() {
        members().member("brs-picker", PASSWORD, "모음지기");
        members().member("brs-author", PASSWORD, "서버만드는곰");
        members().admin("brs-super", PASSWORD, AdminRole.SUPER_ADMIN);
        boards("brs", "사이트 모음 그룹");
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    @AfterAll
    void backToTheNewestPosts() {
        siteSettings().put(SiteCollectionFirstPage.KEY, SiteCollectionFirstPage.LATEST);
        siteSettings().put(SiteCollectionSwitch.KEY, "false");
    }

    @Test
    void aManagerFillsTheFirstPage() throws Exception {
        as("brs-author", () -> {
            write("brs_open", "집에서 쓰는 24U 랙 구축기", picture(800, 600, new Color(0xd9d2c5), new Color(0x23282f)));
            write("brs_open", "백업은 왜 세 벌이어야 할까", null);
            write("brs_members", "배선 정리 전과 후", picture(600, 800, new Color(0x343a46), new Color(0xe2773a)));
            write("brs_open", "조용한 미니 서버 만들기", picture(800, 600, new Color(0xc9d6d2), new Color(0x30363a)));
        });
        asAdministrator("brs-super", this::makesIt);
        as("brs-picker", this::fillsIt);
        for (int width : new int[]{1280, 390}) {
            openPage(new Browser.NewContextOptions().setViewportSize(width, 900));
            page.navigate("/");
            assertThat(page.locator(".sc-head h1")).hasText("올해의 구축기");
            assertThat(page.locator(".pc-tiles > li")).hasCount(3);
            screenshot("site-collection-" + width);
            expectNoSidewaysScroll("first page " + width);
            expectOneTextSize("first page " + width);
            page.navigate("/site-collections");
            assertThat(page.locator(".sc-all > li", new Page.LocatorOptions().setHasText("올해의 구축기"))).hasCount(1);
            screenshot("site-collection-all-" + width);
            expectNoSidewaysScroll("all " + width);
            expectOneTextSize("all " + width);
            closePageAndCheckTheConsole();
        }
        as("brs-author", () -> {
            page.navigate("/");
            page.locator("#recent-posts a", new Page.LocatorOptions().setHasText("24U")).first().click();
            assertThat(page.locator("#site-collection-note")).containsText("올해의 구축기");
            screenshot("site-collection-author");
            page.locator("#site-collection-note button").click();
            agree();
            assertThat(page.locator("#site-collection-note")).containsText("바로 내렸고");
            screenshot("site-collection-taken-down");
        });
        as("brs-picker", () -> {
            page.navigate("/my/site-collections");
            assertThat(page.locator(".fresh-requests")).hasText("1");
            page.navigate("/my/site-collections/requests");
            assertThat(page.locator("#content")).containsText("집에서 쓰는 24U 랙 구축기");
            screenshot("site-collection-requests");
            phone("requests");
        });
    }

    private void makesIt() {
        page.navigate("/admin/site-collections");
        page.locator("#new-collection").click();
        page.locator("#collection-dialog input[name=title]").fill("올해의 구축기");
        page.locator("#collection-dialog input[name=find]").fill("모음지기");
        page.locator("#find-manager").click();
        assertThat(page.locator("#no-manager")).isHidden();
        assertThat(page.locator("#found-managers input:checked")).hasValue("brs-picker");
        page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("build/browser-screenshots/site-collection-new.png")));
        page.locator("#collection-submit").click();
        assertThat(page.locator(".collection-row", new Page.LocatorOptions().setHasText("올해의 구축기"))).containsText("모음지기");
        screenshot("site-collection-admin");

        page.navigate("/admin/settings");
        page.locator("#setting-query").fill(SiteCollectionFirstPage.KEY);
        var row = page.locator("tr.setting-row[data-key='" + SiteCollectionFirstPage.KEY + "']");
        row.locator(".edit-setting").click();
        assertThat(page.locator("#choice-options label", new Page.LocatorOptions().setHasText("올해의 구축기"))).hasCount(1);
        page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("build/browser-screenshots/site-collection-first-page-setting.png")));
        page.locator("#choice-options label", new Page.LocatorOptions().setHasText("올해의 구축기")).click();
        page.locator("#setting-submit").click();
        page.waitForLoadState();
        assertThat(row.locator(".setting-value")).hasText("올해의 구축기");
    }

    private void fillsIt() throws Exception {
        page.navigate("/my/site-collections");
        for (var title : new String[]{"24U 랙", "백업은", "배선 정리", "조용한 미니"}) {
            page.locator("nav[aria-label='모음 관리'] a", new Page.LocatorOptions().setHasText("글 찾아 넣기")).click();
            page.locator("#content input[name=q]").fill(title);
            page.locator("#find-form button[type=submit]").click();
            var found = page.locator(".found-post", new Page.LocatorOptions().setHasText(title))
                    .filter(new Locator.FilterOptions().setHasText("서버만드는곰"));
            found.locator("button[aria-label*='모음에 넣기']").click();
            assertThat(found).containsText("실림");
        }
        page.navigate("/my/site-collections");
        page.locator("#collection-open").click();
        assertThat(page.locator("#collection-state")).containsText("첫 화면으로 쓰고 있습니다");
        screenshot("site-collection-posts");
        phone("posts");
        page.navigate("/my/site-collections");
        page.locator("nav[aria-label='모음 관리'] a", new Page.LocatorOptions().setHasText("글 찾아 넣기")).click();
        screenshot("site-collection-find");
        phone("find");
        page.locator("nav[aria-label='모음 관리'] a", new Page.LocatorOptions().setHasText("꾸미기")).click();
        page.locator("input[name=intro]").fill("서버를 만들고 굴리며 적어 둔 기록 가운데 골라 모았습니다.");
        page.locator("#name-form button[type=submit]").click();
        assertThat(page.locator("input[name=intro]")).hasValue("서버를 만들고 굴리며 적어 둔 기록 가운데 골라 모았습니다.");
        pick("style", "MAGAZINE");
        assertThat(page.locator("#preview .pc-magazine")).isVisible();
        pick("style", "TILES");
        assertThat(page.locator("#preview .pc-tiles")).isVisible();
        openFooter().click();
        assertThat(page.locator("#footer-text")).isHidden();
        page.keyboard().type("매주 월요일에 새 글을 더합니다.");
        page.locator("form[action$='/footer'] input[type=file]").setInputFiles(picture(80, 40, new Color(0xc9d6d2), new Color(0x30363a)));
        var footerPicture = page.locator("form[action$='/footer'] .rich-input img.rich-image");
        assertThat(footerPicture).hasJSProperty("naturalWidth", 80);
        page.locator("form[action$='/footer'] button[type=submit]").last().click();
        page.waitForURL(url -> url.endsWith("#footer"));
        assertThat(openFooter()).containsText("매주 월요일에");
        assertThat(footerPicture).hasJSProperty("naturalWidth", 80);
        screenshot("site-collection-look");
        phone("look");
    }

    private void phone(String name) {
        page.setViewportSize(390, 844);
        expectNoSidewaysScroll(name + " 390");
        screenshot("site-collection-" + name + "-390");
        page.setViewportSize(1280, 900);
    }

    private interface Visit {
        void run() throws Exception;
    }

    private void as(String member, Visit visit) throws Exception {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900));
        signInAs(member, PASSWORD);
        visit.run();
        closePageAndCheckTheConsole();
    }

    private void asAdministrator(String username, Visit visit) throws Exception {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 900));
        page.navigate(ADMIN_LOGIN);
        page.locator("#username").fill(username);
        page.locator("#password").fill(PASSWORD);
        page.locator("#password").press("Enter");
        page.waitForURL(url -> url.endsWith("/admin/dashboard"));
        visit.run();
        closePageAndCheckTheConsole();
    }
}
