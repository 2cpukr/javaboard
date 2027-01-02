package com.javaboard.browser;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Color;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * The site's 모음 in headless Chromium: a super administrator says which members look after it, they pick posts, order them by dragging,
 * dress and open it, an author takes a post down, a visitor looks at it on a desktop and a phone and is asked to sign in for a post for
 * members, and a member's nickname leads to their own collection. Nothing is
 * refused by the page's security policy and nothing scrolls sideways. Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class SiteCollectionBrowserTest extends CollectionBrowserTestSupport {

    private static final String PASSWORD = "Br0wser!site";

    @BeforeAll
    void seed() {
        members().member("brs-picker", PASSWORD, "모음지기");
        members().member("brs-second", PASSWORD, "글고르미");
        members().member("brs-other", PASSWORD, "지나가는이");
        members().member("brs-author", PASSWORD, "서버만드는곰");
        members().admin("brs-super", PASSWORD, AdminRole.SUPER_ADMIN);
        boards("brs", "모음 그룹");
        siteSettings().put(SiteCollectionSwitch.KEY, "true");
        siteSettings().put(CollectionSwitch.KEY, "true");
    }

    @Test
    void aManagerFillsACollection() throws Exception {
        as("brs-author", () -> {
            write("brs_open", "집에서 쓰는 24U 랙 구축기", picture(800, 600, new Color(0xd9d2c5), new Color(0x23282f)));
            write("brs_open", "백업은 왜 세 벌이어야 할까", null);
            write("brs_members", "배선 정리 전과 후", picture(600, 800, new Color(0x343a46), new Color(0xe2773a)));
            write("brs_open", "조용한 미니 서버 만들기", picture(800, 600, new Color(0xc9d6d2), new Color(0x30363a)));
            page.locator("#collection-button button, button:has-text('모음넣기')").first().click();
            page.navigate("/my/collection");
            page.locator("#collection-open").click();
        });
        asAdministrator("brs-super", this::makesIt);
        as("brs-picker", this::fillsIt);
        for (int width : new int[]{1280, 390}) {
            openPage(new Browser.NewContextOptions().setViewportSize(width, 900));
            page.navigate("/");
            assertThat(page.locator("a[href='/moum/']")).hasCount(0);
            page.navigate("/moum/");
            assertThat(page.locator(".pc-head h1")).hasText("올해의 구축기");
            assertThat(page.locator(".pc-tiles > li")).hasCount(4);
            screenshot("site-collection-" + width);
            expectNoSidewaysScroll("collection " + width);
            expectOneTextSize("collection " + width);
            page.locator("a.pc-title, .pc-tiles a", new Page.LocatorOptions().setHasText("배선 정리 전과 후")).first().click();
            assertThat(page.locator("#username")).isVisible();
            page.locator("#username").fill("brs-other");
            page.locator("#password").fill(PASSWORD);
            page.locator("#password").press("Enter");
            page.waitForURL(url -> url.contains("/boards/brs_members/"));
            closePageAndCheckTheConsole();
        }
        as("brs-other", () -> {
            page.navigate("/moum/");
            page.locator(".pc-tiles .member-name", new Page.LocatorOptions().setHasText("서버만드는곰")).first().click();
            screenshot("site-collection-name-menu");
            page.locator(".member-menu-item", new Page.LocatorOptions().setHasText("모음 바로가기")).click();
            page.waitForURL(url -> url.contains("/moum/") && !url.endsWith("/moum/"));
            assertThat(page.locator(".pc-head h1")).containsText("서버만드는곰");
        });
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
            page.navigate("/my/moum");
            assertThat(page.locator(".fresh-requests")).hasText("1");
            page.navigate("/my/moum/requests");
            assertThat(page.locator("#content")).containsText("집에서 쓰는 24U 랙 구축기");
            screenshot("site-collection-requests");
            phone("requests");
        });
    }

    private Locator managerRow(String member) {
        return page.locator(".manager-row", new Page.LocatorOptions().setHasText(member));
    }

    private void makesIt() {
        page.navigate("/admin/site-collections");
        var box = page.locator("#add-manager input[name=member]");
        for (var member : new String[]{"모음지기", "brs-second"}) {
            box.fill(member);
            page.locator("#add-manager button[type=submit]").click();
            assertThat(managerRow(member)).hasCount(1);
        }
        expectStatus(404);
        box.fill("없는사람");
        page.locator("#add-manager button[type=submit]").click();
        assertThat(page.getByText("닉네임이나 아이디가 똑같은 회원이 없습니다.").filter(new Locator.FilterOptions().setVisible(true))).hasCount(1);
        screenshot("site-collection-admin");
        page.locator(".remove-manager[data-name='글고르미']").click();
        assertThat(page.locator("#remove-dialog")).containsText("글고르미 님을 모음 관리자에서 뺄까요?");
        page.locator("#remove-confirm").click();
        assertThat(managerRow("글고르미")).hasCount(0);
        box.fill("글고르미");
        page.locator("#add-manager button[type=submit]").click();
        assertThat(managerRow("글고르미")).hasCount(1);
    }

    private void fillsIt() throws Exception {
        page.navigate("/my/moum");
        for (var title : new String[]{"24U 랙", "백업은", "배선 정리", "조용한 미니"}) {
            page.locator("nav[aria-label='모음 관리'] a", new Page.LocatorOptions().setHasText("글 찾아 넣기")).click();
            page.locator("#content input[name=q]").fill(title);
            page.locator("#find-form button[type=submit]").click();
            var found = page.locator(".found-post", new Page.LocatorOptions().setHasText(title))
                    .filter(new Locator.FilterOptions().setHasText("서버만드는곰"));
            found.locator("button[aria-label*='모음에 넣기']").click();
            assertThat(found).containsText("실림");
        }
        page.navigate("/my/moum");
        page.locator("#collection-open").click();
        assertThat(page.locator("#collection-state")).containsText("열려 있음");
        var first = page.locator(".picked-post").first();
        assertThat(first).containsText("조용한 미니");
        first.locator(".pc-grip").focus();
        page.keyboard().press("ArrowDown");
        assertThat(page.locator(".picked-post").first()).containsText("배선 정리");
        page.locator(".picked-post", new Page.LocatorOptions().setHasText("24U 랙")).locator(".pc-to-top").click();
        assertThat(page.locator(".picked-post").first()).containsText("모음지기 님이 넣음");
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.reload();
        assertThat(page.locator(".picked-post").first()).containsText("24U 랙");
        screenshot("site-collection-posts");
        phone("posts");
        page.navigate("/my/moum");
        page.locator("nav[aria-label='모음 관리'] a", new Page.LocatorOptions().setHasText("글 찾아 넣기")).click();
        screenshot("site-collection-find");
        phone("find");
        page.locator("nav[aria-label='모음 관리'] a", new Page.LocatorOptions().setHasText("꾸미기")).click();
        page.locator("input[name=intro]").fill("서버를 만들고 굴리며 적어 둔 기록 가운데 골라 모았습니다.");
        page.locator("input[name=title]").fill("올해의 구축기");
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
