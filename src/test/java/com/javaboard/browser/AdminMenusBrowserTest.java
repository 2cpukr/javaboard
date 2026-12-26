package com.javaboard.browser;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.admin.menu.AdminMenuLayoutChangedEvent;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/** 메뉴 관리: menus and groups dragged to their place, hidden and found once unlocked, and an administrator's permissions; never a reload. */
@BrowserTest
class AdminMenusBrowserTest extends AdminBrowserTestSupport {

    private static final Pattern FADED = Pattern.compile("\\bmenu-faded\\b");

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ApplicationEventPublisher events;

    private List<Map<String, Object>> menus;
    private List<Map<String, Object>> groups;

    @BeforeEach
    void openScreen() {
        menus = jdbcTemplate.queryForList("SELECT menu_key, group_id, sort_order FROM admin_menu_positions");
        groups = jdbcTemplate.queryForList("SELECT id, sort_order FROM admin_menu_groups");
        page.navigate("/admin/menus");
        page.evaluate("() => { window.sameDocument = true; }");
    }

    @AfterEach
    void putBack() {
        menus.forEach(menu -> jdbcTemplate.update(
                "UPDATE admin_menu_positions SET group_id = ?, sort_order = ?, hidden = FALSE WHERE menu_key = ?",
                menu.get("group_id"), menu.get("sort_order"), menu.get("menu_key")));
        groups.forEach(group -> jdbcTemplate.update("UPDATE admin_menu_groups SET sort_order = ? WHERE id = ?",
                group.get("sort_order"), group.get("id")));
        events.publishEvent(new AdminMenuLayoutChangedEvent());
    }

    private Locator row(String key) {
        return page.locator(".menu-row[data-key='" + key + "']");
    }

    private Locator card(String group) {
        return page.locator(".menu-card[data-group-name='" + group + "']");
    }

    private void unlock() {
        page.locator("#layout-lock").click();
        assertThat(page.locator("#menu-screen")).hasAttribute("data-mode", "arrange");
    }

    private Locator sidebar(String key) {
        return page.locator("#admin-menu a[href='/admin/" + key + "']");
    }

    /** Presses the element, moves to near the top (or the bottom) of the target and lets go there (or not yet). */
    private void drag(Locator source, Locator target, boolean top, boolean letGo) {
        target.scrollIntoViewIfNeeded();
        source.scrollIntoViewIfNeeded();
        var from = source.boundingBox();
        page.mouse().move(from.x + 60, from.y + from.height / 2);
        page.mouse().down();
        page.mouse().move(from.x + 70, from.y + from.height / 2 + 8);
        var to = target.boundingBox();
        page.mouse().move(to.x + 80, top ? to.y + 4 : to.y + to.height - 4, new Mouse.MoveOptions().setSteps(6));
        if (letGo) {
            page.mouse().up();
        }
    }

    private void expectSameDocument() {
        assertThat(page.evaluate("() => window.sameDocument === true")).isEqualTo(true);
    }

    @Test
    void menusAndGroupsAreDraggedToTheirPlaceAndTheSidebarFollowsWithoutAReload() {
        page.setViewportSize(1440, 1800);
        // Locked as the screen opens: nothing to drag or press by mistake.
        assertThat(row("popup-stats").locator(".drag-grip")).isHidden();
        assertThat(row("popup-stats").locator(".menu-more")).isHidden();
        assertThat(page.locator("#reset-menus")).isHidden();
        drag(row("popup-stats"), row("banners"), true, false);
        assertThat(page.locator("body > .menu-row")).hasCount(0);
        page.mouse().up();
        screenshot("admin-menus-locked");

        unlock();
        drag(row("popup-stats"), row("banners"), true, false);
        assertThat(page.locator("body > .menu-row")).isVisible();
        // What the window shows only: for a full page the browser resizes the window, which scrolls the page under the
        // pointer and loses the place when the page is taller than the window (as with groups other tests made).
        page.screenshot(new Page.ScreenshotOptions().setPath(SCREENSHOTS.resolve("admin-menus-drag.png")));
        page.mouse().up();
        expectNotice("메뉴 '팝업 통계'을(를) '배너'(으)로 옮겼습니다.");
        assertThat(card("배너").locator(".menu-row[data-key='popup-stats'] + .menu-row")).hasAttribute("data-key", "banners");
        assertThat(card("팝업").locator(".menu-count")).hasText("1");
        assertThat(page.locator("#admin-menu li:has(a[href='/admin/popup-stats']) + li a")).hasAttribute("href", "/admin/banners");

        // Escape gives up a drag, and dropping a menu where it was saves nothing.
        drag(row("popups"), row("settings"), true, false);
        page.keyboard().press("Escape");
        page.mouse().up();
        assertThat(card("팝업").locator(".menu-row")).hasAttribute("data-key", "popups");

        drag(card("배너").locator(".menu-card-head"), card("사이트").locator(".menu-card-head"), true, true);
        expectNotice("그룹 '배너'의 순서를 바꿨습니다.");
        assertThat(page.locator(".menu-card").first()).hasAttribute("data-group-name", "배너");
        assertThat(page.locator("#admin-menu li.nav-group").first()).hasText("배너");
        page.locator("#layout-lock").click();
        assertThat(row("popups").locator(".menu-more")).isHidden();
        expectSameDocument();
    }

    @Test
    void menusAreHiddenAndFound() {
        page.setViewportSize(1440, 1800);
        unlock();
        drag(row("minigames"), page.locator("[data-hidden-menus]"), false, true);
        expectNotice("메뉴 '미니 게임'을(를) 왼쪽 메뉴에서 숨겼습니다.");
        assertThat(page.locator("[data-hidden-menus] .menu-row")).hasAttribute("data-key", "minigames");
        assertThat(sidebar("minigames")).hasCount(0);
        row("minigames").locator(".menu-more").click();
        page.locator("#menu-actions button:text-is('다시 보이기')").click();
        expectNotice("메뉴 '미니 게임'을(를) 다시 보입니다.");
        assertThat(sidebar("minigames")).hasCount(1);
        assertThat(row("minigames").locator(".menu-more")).isFocused();

        page.locator("#menu-search").fill("배너");
        assertThat(row("banners")).not().hasClass(FADED);
        assertThat(row("members")).hasClass(FADED);
        page.locator("#menu-search").fill("");
        assertThat(row("members")).not().hasClass(FADED);

        assertThat(row("mail").locator(".super-only")).hasAttribute("title", "최고 관리자만");
        assertThat(row("members").locator(".super-only")).hasCount(0);
    }

    /** One administrator's permissions are set while the arrangement is locked, and nothing changes until saved. */
    @Test
    void anAdministratorIsGivenTheirMenusOnTheBoard() {
        if (userRepository.findByUsername("browser-menu-viewer").isEmpty()) {
            members().admin("browser-menu-viewer", PASSWORD, AdminRole.ADMIN);
        }
        page.setViewportSize(1440, 1800);
        page.navigate("/admin/menus");
        assertThat(row("members").locator(".menu-levels")).isHidden();
        unlock();
        assertThat(page.locator("#menu-admin")).isDisabled();
        page.locator("#layout-lock").click();

        page.locator("#menu-admin").selectOption(new SelectOption().setLabel("browser-menu-viewer"));
        assertThat(page.locator("#permission-title")).hasText("browser-menu-viewer의 권한");
        assertThat(level("members", "NONE")).isChecked();
        assertThat(row("mail").locator(".menu-levels")).hasCount(0);
        assertThat(page.locator("#permission-bar")).isHidden();

        press("site-collections", "관리");
        press("members", "보기");
        assertThat(page.locator("#permission-count")).hasText("2");
        screenshot("admin-menus-permissions");
        page.locator("#permission-undo").click();
        assertThat(level("members", "NONE")).isChecked();
        assertThat(page.locator("#permission-bar")).isHidden();

        press("site-collections", "관리");
        page.locator("#permission-save").click();
        expectNotice("관리자 'browser-menu-viewer'의 메뉴 권한을 저장했습니다.");
        assertThat(page.locator("#permission-bar")).isHidden();

        // Levels not saved are asked about before the arrangement is unlocked or someone else is shown.
        press("members", "보기");
        page.locator("#layout-lock").click();
        page.locator(".ask-box-no").click();
        assertThat(level("members", "READ")).isChecked();
        page.locator("#layout-lock").click();
        answer("저장 안 함");
        assertThat(page.locator("#menu-screen")).hasAttribute("data-mode", "arrange");
        assertThat(page.locator("#menu-admin")).hasValue("");

        page.navigate("/admin/users");
        page.locator(".menu-permissions[data-username='browser-menu-viewer']").click();
        assertThat(page.locator("#permission-title")).hasText("browser-menu-viewer의 권한");
        assertThat(level("site-collections", "MANAGE")).isChecked();
        assertThat(level("members", "NONE")).isChecked();
        page.setViewportSize(390, 844);
        screenshot("admin-menus-permissions-phone");
    }

    /** Every level is sent at once, so those another tab saved meanwhile are shown first, with what was chosen here. */
    @Test
    void levelsSavedInAnotherTabAreNotPutBack() {
        if (userRepository.findByUsername("browser-menu-two-tabs").isEmpty()) {
            members().admin("browser-menu-two-tabs", PASSWORD, AdminRole.ADMIN);
        }
        var older = page;
        chooseTwoTabs();
        press("members", "보기");
        page = older.context().newPage();
        chooseTwoTabs();
        press("banners", "관리");
        page.locator("#menu-granter").check();
        page.locator("#permission-save").click();
        expectNotice("관리자 'browser-menu-two-tabs'의 메뉴 권한을 저장했습니다.");

        page.close();
        page = older;
        var told = new ArrayList<String>();
        page.onDialog(dialog -> told.add(dialog.message()));
        page.locator("#permission-save").click();
        assertThat(level("banners", "MANAGE")).isChecked();
        assertThat(told).singleElement().asString().contains("browser-menu-two-tabs의 권한이 바뀌어 저장하지 않았습니다.");
        assertThat(page.locator("#menu-granter")).isChecked();
        assertThat(level("members", "READ")).isChecked();
        assertThat(page.locator("#permission-count")).hasText("1");
        page.locator("#permission-save").click();
        expectNotice("관리자 'browser-menu-two-tabs'의 메뉴 권한을 저장했습니다.");
        page.navigate("/admin/dashboard");
        chooseTwoTabs();
        assertThat(level("banners", "MANAGE")).isChecked();
        assertThat(level("members", "READ")).isChecked();
        assertThat(page.locator("#menu-granter")).isChecked();
    }

    private void chooseTwoTabs() {
        page.navigate("/admin/menus");
        page.locator("#menu-admin").selectOption(new SelectOption().setLabel("browser-menu-two-tabs"));
        assertThat(page.locator("#permission-title")).hasText("browser-menu-two-tabs의 권한");
    }

    /** Leaving with levels not saved is asked in our own box, never by the browser's "leave site?". */
    @Test
    void leavingWithLevelsNotSavedOffersToSaveThem() {
        if (userRepository.findByUsername("browser-menu-leaver").isEmpty()) {
            members().admin("browser-menu-leaver", PASSWORD, AdminRole.ADMIN);
        }
        page.setViewportSize(1440, 900);
        page.navigate("/admin/menus");
        page.locator("#menu-admin").selectOption(new SelectOption().setLabel("browser-menu-leaver"));
        press("members", "보기");
        press("banners", "보기");
        var asked = page.locator(".ask-box");
        page.locator("header .menus-link").click();
        assertThat(asked).containsText("browser-menu-leaver의 바꾼 권한 2개를 저장할까요?");
        assertThat(asked).containsText("아직 저장하지 않았습니다.");
        assertThat(asked.locator("button")).hasText(new String[]{"계속 고치기", "저장 안 함", "저장하고 이동"});
        assertThat(asked.locator(".ask-box-yes")).isFocused();
        page.keyboard().press("Tab");
        assertThat(asked.locator(".ask-box-no")).isFocused();
        page.keyboard().press("Shift+Tab");
        assertThat(asked.locator(".ask-box-yes")).isFocused();
        screenshot("admin-menus-leaving");
        page.keyboard().press("Escape");
        assertThat(asked).hasCount(0);
        assertThat(level("members", "READ")).isChecked();

        page.locator("header form.logout button").click();
        answer("계속 고치기");
        assertThat(level("members", "READ")).isChecked();

        page.locator("header .menus-link").click();
        answer("저장하고 이동");
        expectNotice("관리자 'browser-menu-leaver'의 메뉴 권한을 저장했습니다.");
        assertThat(page.locator("#menu-screen")).hasAttribute("data-mode", "locked");
        page.locator("#menu-admin").selectOption(new SelectOption().setLabel("browser-menu-leaver"));
        assertThat(level("members", "READ")).isChecked();
        press("members", "관리");
        page.setViewportSize(360, 740);
        page.locator("#admin-menu-toggle").click();
        sidebar("members").click();
        screenshot("admin-menus-leaving-phone");
        answer("저장 안 함");
        page.waitForURL("**/admin/members");
        page.navigate("/admin/menus");
        page.locator("#menu-admin").selectOption(new SelectOption().setLabel("browser-menu-leaver"));
        assertThat(level("members", "READ")).isChecked();

        press("members", "관리");
        page.reload();
        expectTheBrowserAsked(); // And did not before.
    }

    private void answer(String label) {
        page.locator(".ask-box button:text-is('" + label + "')").click();
    }

    /** An administrator trusted with it by a super administrator gives others what they have, and nothing more. */
    @Test
    void anAdministratorTrustedWithItGivesUpToTheirOwn() {
        for (var name : List.of("browser-menu-deputy", "browser-menu-worker")) {
            if (userRepository.findByUsername(name).isEmpty()) {
                members().admin(name, PASSWORD, AdminRole.ADMIN);
            }
        }
        page.setViewportSize(1440, 1000);
        page.navigate("/admin/menus");
        page.locator("#menu-admin").selectOption(new SelectOption().setLabel("browser-menu-worker"));
        press("popups", "관리");
        press("banners", "관리");
        page.locator("#permission-save").click();
        expectNotice("관리자 'browser-menu-worker'의 메뉴 권한을 저장했습니다.");

        page.locator("#menu-admin").selectOption(new SelectOption().setLabel("browser-menu-deputy"));
        assertThat(page.locator("#permission-title")).hasText("browser-menu-deputy의 권한");
        page.locator("#menu-granter").check();
        assertThat(page.locator("#permission-granter")).isVisible();
        assertThat(page.locator("#permission-menus")).isHidden();
        page.locator("#permission-undo").click();
        assertThat(page.locator("#menu-granter")).not().isChecked();
        page.locator("#menu-granter").check();
        press("site-collections", "관리");
        press("boards", "보기");
        press("banners", "보기");
        page.locator("#permission-save").click();
        expectNotice("관리자 'browser-menu-deputy'의 메뉴 권한을 저장했습니다.");
        screenshot("admin-menus-trusting");

        openPage(new com.microsoft.playwright.Browser.NewContextOptions().setViewportSize(1440, 1000));
        page.navigate("/admin/login");
        page.locator("#username").fill("browser-menu-deputy");
        page.locator("#password").fill(PASSWORD);
        page.locator("button[type=submit]").click();
        page.waitForURL("**/admin/dashboard");
        page.locator("header .menus-link").click();
        assertThat(page.locator("#layout-lock")).isHidden();
        assertThat(row("popups")).isHidden();
        assertThat(card("팝업")).isHidden();
        var worker = userRepository.findByUsername("browser-menu-worker").orElseThrow().getId();
        var id = jdbcTemplate.queryForObject("SELECT id FROM admin_users WHERE user_id = ?", Long.class, worker);
        page.locator("#menu-admin").selectOption(String.valueOf(id));
        // Above their own: shown, not changed.
        assertThat(row("popups").locator(".menu-fixed")).hasText("관리");
        assertThat(row("banners").locator(".menu-fixed")).hasText("관리");
        assertThat(row("banners").getByRole(com.microsoft.playwright.options.AriaRole.RADIOGROUP)).isHidden();
        assertThat(card("팝업").locator(".menu-card-head .set-levels").first()).isHidden();
        assertThat(card("팝업").locator(".menu-count")).hasText("1");
        assertThat(row("members")).isHidden();
        assertThat(level("boards", "MANAGE")).hasCount(0);
        page.locator("#permission-all .set-levels[data-level=MANAGE]").click();
        assertThat(level("site-collections", "MANAGE")).isChecked();
        assertThat(level("boards", "READ")).isChecked();
        assertThat(page.locator("#permission-count")).hasText("2");
        screenshot("admin-menus-deputy");
        page.locator("#permission-save").click();
        assertThat(page.locator("#admin-notice")).isVisible();
        assertThat(page.locator("#permission-bar")).isHidden();
        assertThat(row("popups").locator(".menu-fixed")).hasText("관리");
        page.setViewportSize(390, 844);
        screenshot("admin-menus-deputy-phone");
    }

    private Locator level(String key, String level) {
        return page.locator("input[name='level-" + key + "'][value=" + level + "]");
    }

    private void press(String key, String label) {
        row(key).locator(".menu-levels label").getByText(label).click();
    }

    /** Wide screens open the screen from the header, phones from the folded menu. */
    @Test
    void theScreenOpensFromTheHeaderAndOnAPhoneFromTheMenu() {
        page.navigate("/admin/dashboard");
        assertThat(sidebar("menus")).isHidden();
        page.locator("header .menus-link").click();
        page.waitForURL("**/admin/menus");
        assertThat(page.locator("header .menus-link")).hasAttribute("aria-current", "page");

        page.setViewportSize(390, 844);
        assertThat(page.locator("header .menus-link")).isHidden();
        page.locator("#admin-menu-toggle").click();
        assertThat(sidebar("menus")).isVisible();
    }

    /** One column on a phone, where the handle drags and the page scrolls elsewhere. */
    @Test
    void theBoardIsOneColumnOnAPhone() {
        page.setViewportSize(390, 844);
        unlock();
        var first = card("사이트").boundingBox();
        var second = card("차단").boundingBox();
        assertThat(second.y).isGreaterThan(first.y + first.height);
        assertThat(second.x).isEqualTo(first.x);
        row("mail").locator(".menu-more").click();
        page.locator("#menu-actions button:text-is('맨 위로')").click();
        expectNotice("메뉴 '메일 설정'의 순서를 바꿨습니다.");
        assertThat(card("사이트").locator(".menu-row").first()).hasAttribute("data-key", "mail");
        screenshot("admin-menus-phone");
    }
}
