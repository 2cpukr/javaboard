package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.Test;


import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The home page layout in headless Chromium: two columns with the sidebar on the right on a desktop,
 * where visitors get only the logo in the header (a phone's page is in
 * SidebarMenuBrowserTest). Screenshots go to build/browser-screenshots.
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
        assertThat(page.locator("#site-header a:visible")).hasCount(1);
        assertThat(page.locator("#site-header a[href='/']")).containsText("javaboard", new com.microsoft.playwright.assertions.LocatorAssertions.ContainsTextOptions().setIgnoreCase(true));
        // On a wide screen visitors sign in and sign up from the sidebar login card, not from the header (its icons are for phones).
        assertThat(page.locator("#site-header-actions")).isHidden();
        assertThat(page.locator("#login-card a[href='/register']")).isVisible();
        assertThat(page.locator("#site-footer")).isVisible();
    }
}
