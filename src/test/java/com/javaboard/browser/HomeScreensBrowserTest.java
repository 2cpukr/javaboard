package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.Test;


import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The home page layout in headless Chromium: two columns with the sidebar on the right on a desktop, one column with
 * the login card first on a small phone; visitors get only the logo in the header (the members' hamburger menu is in
 * MemberScreensBrowserTest). Screenshots go to build/browser-screenshots.
 */
@BrowserTest
class HomeScreensBrowserTest extends BrowserTestSupport {

    @Test
    void onADesktopTheSidebarSitsRightOfTheContentAndTheHeaderHasOnlyTheLogo() {
        openPage(new Browser.NewContextOptions().setViewportSize(1280, 800));
        page.navigate("/");
        screenshot("home-desktop");

        var content = page.locator("#content").boundingBox();
        var sidebar = page.locator("#site-sidebar").boundingBox();
        assertThat(sidebar.x).as("sidebar right of the content").isGreaterThan(content.x + content.width - 1);
        assertThat(sidebar.width / (content.width + sidebar.width)).as("sidebar share").isBetween(0.2, 0.27);
        assertThat(page.locator("#menu-toggle")).hasCount(0);
        assertThat(page.locator("#site-header a")).hasCount(1);
        assertThat(page.locator("#site-header a[href='/']")).containsText("javaboard", new com.microsoft.playwright.assertions.LocatorAssertions.ContainsTextOptions().setIgnoreCase(true));
        // Visitors sign in and sign up from the sidebar login card only, not from the header.
        assertThat(page.locator("#site-header a[href='/login'], #site-header a[href='/register']")).hasCount(0);
        assertThat(page.locator("#login-card a[href='/register']")).isVisible();
    }

    @Test
    void onAPhoneEverythingStacksWithTheLoginCardFirst() {
        openPage(new Browser.NewContextOptions().setViewportSize(360, 740).setIsMobile(true).setHasTouch(true));
        page.navigate("/");
        screenshot("home-mobile");

        var content = page.locator("#content").boundingBox();
        var sidebar = page.locator("#site-sidebar").boundingBox();
        assertThat(sidebar.y + sidebar.height).as("login card above the content").isLessThanOrEqualTo(content.y);
        expectNoSidewaysScroll("home-mobile");

        // Visitors have nothing to fold: no hamburger, only the logo.
        assertThat(page.locator("#menu-toggle, #mobile-menu")).hasCount(0);
        page.locator("#login-card a[href='/register']").click();
        page.waitForURL("**/register");
        assertThat(page.locator("h1")).hasText("회원가입");
    }
}
