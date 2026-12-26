package com.javaboard.browser;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.admin.menu.AdminMenuLayoutChangedEvent;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.options.SelectOption;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/** 메뉴 관리: menus and groups dragged to their place, hidden, found, and seen as another administrator; never a reload. */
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
        drag(row("popup-stats"), row("banners"), true, false);
        assertThat(page.locator("body > .menu-row")).isVisible();
        screenshot("admin-menus-drag");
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
        expectSameDocument();
    }

    @Test
    void menusAreHiddenFoundAndSeenAsAnotherAdministrator() {
        page.setViewportSize(1440, 1800);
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

        if (userRepository.findByUsername("browser-menu-viewer").isEmpty()) {
            members().admin("browser-menu-viewer", PASSWORD, AdminRole.ADMIN);
        }
        page.navigate("/admin/menus");
        page.locator("#menu-viewer").selectOption(new SelectOption().setLabel("browser-menu-viewer"));
        assertThat(row("members")).hasClass(FADED);
        // A padlock on the menus nobody else can have.
        assertThat(row("mail").locator(".super-only")).hasAttribute("title", "최고 관리자만");
        assertThat(row("members").locator(".super-only")).hasCount(0);
        screenshot("admin-menus-viewer");
        page.locator("#menu-viewer").selectOption("");
        assertThat(row("members")).not().hasClass(FADED);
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
