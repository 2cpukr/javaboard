package com.javaboard.browser;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.support.BrowserTestSupport;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Drives the admin screens in headless Chromium against the test server, so the page scripts (dialogs, fetch calls
 * with the CSRF header, error lists, the shared notice) are exercised the way an administrator uses them. Every test
 * starts signed in as a super administrator. One class per area of the menu; a new screen's test goes to its area.
 */
abstract class AdminBrowserTestSupport extends BrowserTestSupport {

    protected static final String PASSWORD = "Br0wser!pass";
    protected static final String SUPER_ADMIN = "browser-super";

    /** The pages the browser asked about in its own words ("사이트에서 나가시겠습니까?") before they were left. */
    private final List<String> askedByTheBrowser = new ArrayList<>();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserGroupRepository userGroups;

    @Autowired
    private BoardGroupRepository boardGroups;

    @Autowired
    private BoardRepository boards;

    @Autowired
    private AclPolicyRepository policies;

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

    /** A board anyone may open, in a group of its own (for the banner places on a board's list). */
    protected void boardForVisitors(String code, String name) {
        var group = boardGroups.save(new BoardGroup(code + "_group", name + " 그룹", 90, true));
        var board = boards.save(new Board(group, code, new BoardSettings(name, null, 15, DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        for (var permission : List.of(AclPermission.LIST, AclPermission.READ)) {
            policies.save(AclPolicy.allow("BOARD", String.valueOf(board.getId()), permission, AclSubjectType.LEVEL, "1"));
        }
    }

    @BeforeEach
    void signIn() {
        openPage(new Browser.NewContextOptions());
        askedByTheBrowser.clear();
        page.onDialog(dialog -> {
            if (dialog.type().equals("beforeunload")) {
                askedByTheBrowser.add(page.url());
            }
        });
        page.navigate("/admin/login");
        assertThat(page.locator(".social-login")).hasCount(0);
        page.locator("#username").fill(SUPER_ADMIN);
        page.locator("#password").fill(PASSWORD);
        page.locator("button[type=submit]").click();
        page.waitForURL("**/admin/dashboard");
    }

    /** Whatever is left behind is asked about on the page, in our words: what was saved must not make the browser ask. */
    @AfterEach
    void theBrowserAsksNothingByItself() {
        assertThat(askedByTheBrowser).as("pages the browser asked about before they were left").isEmpty();
    }

    /** Unless a page with something unsaved was closed, loaded again or left by its address: then only the browser can ask. */
    protected void expectTheBrowserAsked() {
        assertThat(askedByTheBrowser).as("pages the browser asked about before they were left").hasSize(1);
        askedByTheBrowser.clear();
    }

    /** Presses a menu in the sidebar, opening its group first when it is folded. */
    protected void openFromMenu(String key) {
        var menu = page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/" + key + "']");
        if (!menu.isVisible()) {
            page.locator("nav[aria-label='관리자 메뉴'] li.nav-group:has(~ li a[href='/admin/" + key + "']) button[aria-expanded]").last().click();
        }
        menu.click();
    }

    /** What was changed in a form that stays open is saved: nothing beside its buttons, and a toast told so. */
    protected static void expectSaved(Locator form) {
        assertThat(form.locator("[data-unsaved]")).isEmpty();
        assertThat(form.page().locator(".site-toast")).isVisible();
    }

    /** Saves a form that stays open afterwards, which a toast tells, and leaves it: the list goes to the row saved. */
    protected void saveAndClose(String submit, String message) {
        saveAndLeave(submit, message);
        assertThat(page.locator(".is-arrived")).isInViewport();
    }

    /** saveAndClose for what the list does not show: it is not loaded again for it, or not at a row. */
    protected void saveAndLeave(String submit, String message) {
        page.locator(submit).click();
        var close = page.locator(submit).locator("xpath=ancestor::*[.//*[@data-close]][1]").locator("[data-close]");
        assertThat(close).hasText("닫기");
        expectNotice(message);
        assertThat(page.locator(submit)).isEnabled();
        var loadsAgain = (boolean) page.locator(submit).evaluate("""
                button => [button.closest("dialog"), button.closest("#popup-actions")]
                        .some(box => box && window.adminDialogs.reloads(box))""");
        if (loadsAgain) {
            leaveForTheList(close::click);
        } else {
            close.click();
        }
    }

    /** Leaves a form that was saved: the list is loaded again, and says nothing more, as a toast did when it was saved. */
    protected void leaveForTheList(Runnable leaving) {
        page.evaluate("window.left = true");
        leaving.run();
        page.waitForFunction("() => !window.left && document.readyState === 'complete'");
        assertThat(page.locator(".site-toast")).hasCount(0);
    }

    /** What the shared notice at the top says after a change. */
    protected void expectNotice(String message) {
        assertThat(page.locator(".site-toast")).isVisible();
        assertThat(page.locator(".site-toast")).hasText(message);
    }

    /** Follows a link that opens a new tab, and goes on in this one. */
    protected void followNewTab(Locator link) {
        var address = link.getAttribute("href");
        page.waitForPopup(link::click).close();
        page.navigate(address);
    }
}
