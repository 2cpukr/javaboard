package com.javaboard.browser;

import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Drives the admin screens in headless Chromium against the test server, so the page scripts (dialogs, fetch calls
 * with the CSRF header, error lists, the shared notice) are exercised the way an administrator uses them. Every test
 * starts signed in as a super administrator. One class per area of the menu; a new screen's test goes to its area.
 */
abstract class AdminBrowserTestSupport extends BrowserTestSupport {

    protected static final String PASSWORD = "Br0wser!pass";
    protected static final String SUPER_ADMIN = "browser-super";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserGroupRepository userGroups;

    /** The administrator who signs in, and a member group (BROWSER_BASE) so the groups' screens are not empty. */
    @BeforeAll
    void seedTheAdminArea() {
        if (userRepository.findByUsername(SUPER_ADMIN).isEmpty()) {
            members().admin(SUPER_ADMIN, PASSWORD, AdminRole.SUPER_ADMIN);
        }
        if (userGroups.findAllByOrderBySortOrderAscIdAsc().stream().noneMatch(group -> group.getCode().equals("BROWSER_BASE"))) {
            userGroups.save(new UserGroup("BROWSER_BASE", "브라우저기본", null));
        }
    }

    @BeforeEach
    void signIn() {
        openPage(new Browser.NewContextOptions());
        page.navigate("/admin/login");
        assertThat(page.locator(".social-login")).hasCount(0);
        page.locator("#username").fill(SUPER_ADMIN);
        page.locator("#password").fill(PASSWORD);
        page.locator("button[type=submit]").click();
        page.waitForURL("**/admin/dashboard");
    }

    /** Saves a form that stays open afterwards, and leaves it: the list tells what was saved, at its row. */
    protected void saveAndClose(String submit, String message) {
        page.locator(submit).click();
        var close = page.locator(submit).locator("xpath=ancestor::*[.//*[@data-close]][1]").locator("[data-close]");
        assertThat(close).hasText("닫기"); // It said 취소 until it was saved.
        close.click();
        expectNotice(message);
        assertThat(page.locator("tr.is-arrived")).isInViewport();
    }

    /** What the shared notice at the top says after a change. */
    protected void expectNotice(String message) {
        assertThat(page.locator("#admin-notice")).isVisible();
        assertThat(page.locator("#admin-notice-text")).hasText(message);
    }
}
