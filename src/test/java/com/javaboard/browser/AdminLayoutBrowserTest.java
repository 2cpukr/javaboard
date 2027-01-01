package com.javaboard.browser;

import com.javaboard.domain.board.BoardGroup;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.BrowserTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The admin sign-in page, sidebar, dialogs and what an administrator who may only look sees. */
@BrowserTest
class AdminLayoutBrowserTest extends AdminBrowserTestSupport {

    @Autowired
    private BoardGroupRepository boardGroups;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AclPolicyRepository aclPolicies;

    @Autowired
    private BoardRepository boardRepository;

    @Test
    void theAdminLoginPageFitsPhonesAndLogoutReturnsToIt() {
        page.locator("form.logout button[type=submit]").click();
        page.waitForURL("**/admin/login?logout");
        assertThat(page.locator(".login-notice")).hasText("로그아웃되었습니다.");
        page.setViewportSize(360, 740);
        assertThat(page.locator("main h1")).hasText("관리자 로그인");
        assertThat(page.locator("a[href*='/register'], a[href*='/oauth2/']")).hasCount(0);
        expectNoSidewaysScroll(page.url());
        screenshot("admin-login-mobile");
    }

    @Test
    void anAdminPageKeptForBackIsNotSeenAgainOnceSignedOut() {
        assertThat(hidesWhenShownAgain(page)).as("still signed in: as it was left").isFalse();
        var other = context.newPage();
        other.navigate("/admin/dashboard");
        other.locator("form.logout button[type=submit]").click();
        other.waitForURL("**/admin/login?logout");
        assertThat(hidesWhenShownAgain(page)).isTrue();
        page.waitForURL("**/admin/login");
    }

    @Test
    void theMenuScrollsInsideTheSidebarAndShowsTheCurrentPage() {
        page.setViewportSize(1280, 560);
        page.navigate("/admin/security-logs");
        var sidebar = page.locator("aside.sidebar");
        assertThat(sidebar.evaluate("box => getComputedStyle(box).overflowY")).isEqualTo("auto");
        assertThat((Boolean) sidebar.evaluate("box => box.scrollHeight > box.clientHeight")).isTrue();
        // The last item, the current page, lies inside the dark sidebar, not over the page below it.
        assertThat((Boolean) page.locator("aside.sidebar a.active").evaluate("""
                item => { const a = item.getBoundingClientRect(), s = item.closest('aside').getBoundingClientRect();
                          return a.top >= s.top && a.bottom <= s.bottom; }""")).isTrue();
        assertThat((Number) page.evaluate("window.scrollY")).isEqualTo(0);
        screenshot("admin-menu-short-window");
    }

    /** As on the site (HomeScreensBrowserTest), and the menu's own bar: the mouse is on the menu as the next screen opens. */
    @Test
    void theScrollBarsStayTheSameFromScreenToScreen() {
        page.setViewportSize(1280, 560);
        page.navigate("/admin/dashboard");
        var menu = page.locator("aside.sidebar");
        var bars = List.of(page.locator("html"), menu);
        menu.hover();
        var underTheMouse = bars.stream().map(bar -> style(bar, "scrollbarColor")).toList();
        page.navigate("/admin/security-logs");
        assertThat(bars.stream().map(bar -> style(bar, "scrollbarColor")).toList()).isEqualTo(underTheMouse);
    }

    /** 닫기 and 저장 of every form dialog are at its bottom edge however far a long form is scrolled. */
    @Test
    void theButtonsOfAFormDialogStayInSightWhileItScrolls() {
        var scrolled = 0;
        for (var width : new int[]{1280, 390}) {
            page.setViewportSize(width, 480);
            for (var screen : new String[]{"boards", "board-groups", "banners", "banner-groups", "members", "member-groups",
                    "member-levels", "users", "points", "settings", "policies", "site-collections", "ip-blocks",
                    "email-domain-blocks", "emergency-alerts", "menus"}) {
                page.navigate("/admin/" + screen);
                var problems = page.evaluate("""
                        () => {
                            const wrong = [];
                            let scrolled = 0;
                            for (const dialog of document.querySelectorAll("dialog:has(.admin-dialog-actions)")) {
                                dialog.showModal();
                                const bar = dialog.querySelector(".admin-dialog-actions");
                                if (bar.querySelector("[data-close]").textContent !== "닫기") {
                                    wrong.push(`${dialog.id} is not left by 닫기`);
                                }
                                const inside = dialog.querySelector(".admin-dialog-scroll");
                                const box = inside && getComputedStyle(inside).overflowY === "auto" ? inside : dialog;
                                // On a phone the banner preview comes under the form: the bar goes to the form's end.
                                const end = box === inside || !inside ? 100000 : inside.offsetTop + inside.offsetHeight - box.clientHeight;
                                for (const at of [0, end]) {
                                    box.scrollTop = at;
                                    const edge = dialog.getBoundingClientRect(), it = bar.getBoundingClientRect();
                                    if (Math.abs(edge.bottom - it.bottom) > 1.5 || it.height > 130) {
                                        wrong.push(`${dialog.id} at ${at}: ${it.top}-${it.bottom} in ${edge.top}-${edge.bottom}`);
                                    }
                                }
                                scrolled += box.scrollTop > 0 ? 1 : 0;
                                dialog.close();
                            }
                            return { wrong: wrong.join("; "), scrolled };
                        }""");
                var found = (java.util.Map<?, ?>) problems;
                assertThat(found.get("wrong")).as(screen + " at " + width).isEqualTo("");
                scrolled += ((Number) found.get("scrolled")).intValue();
            }
        }
        assertThat(scrolled).as("dialogs long enough to scroll").isGreaterThan(5);
    }

    /** A long menu: the groups fold, and a name finds a menu whichever group it is in. */
    @Test
    void aFoldedGroupOpensWithAPressAndMenusAreFoundByName() {
        page.setViewportSize(1280, 800);
        page.navigate("/admin/members");
        var menu = page.locator("#admin-menu");
        var mail = menu.locator("a[href='/admin/mail']");
        var group = menu.locator(".nav-group button[aria-expanded]").filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText("사이트")).first();
        assertThat(menu.locator("a.active")).isInViewport();
        assertThat(mail).isHidden();
        group.click();
        assertThat(group).hasAttribute("aria-expanded", "true");
        assertThat(mail).isVisible();
        group.click();
        assertThat(mail).isHidden();

        // Every heading is a group's.
        assertThat(menu.locator(".group-name:text-is('')")).hasCount(0);

        var search = page.locator("#admin-menu-search");
        search.fill("메일");
        assertThat(menu.locator("li.found > a")).hasCount(4);
        assertThat(mail).containsText("사이트");
        assertThat(menu.locator("a.active")).isHidden();
        screenshot("admin-menu-found");
        search.fill("약관방침");
        assertThat(menu.locator("li.found > a")).hasAttribute("href", "/admin/policies");
        search.fill("메뉴 관리");
        assertThat(menu.locator("li.found > a[href='/admin/menus']")).isVisible();
        search.fill("없는메뉴");
        assertThat(page.locator("#admin-menu-none")).hasText("찾는 메뉴가 없습니다.");
        search.press("Escape");
        assertThat(search).hasValue("");
        assertThat(page.locator("#admin-menu-none")).hasText("");
        assertThat(menu.locator("a.active")).isVisible();
        assertThat(mail).isHidden();
        assertThat(menu.locator("a[href='/admin/menus']")).isHidden();
        search.fill("메일 설정");
        search.press("Enter");
        page.waitForURL("**/admin/mail");
        assertThat(mail).isInViewport();
        screenshot("admin-menu-folded");

        page.setViewportSize(390, 800);
        page.locator("#admin-menu-toggle").click();
        search.fill("배너");
        screenshot("admin-phone-menu-found");
        search.press("Escape");
        assertThat(menu).isVisible();
        search.press("Escape");
        assertThat(menu).isHidden();
    }

    /** What is pressed in the menu stays under the pointer: a group's menus open below its name, also where there is no room. */
    @Test
    void whatIsPressedInTheMenuStaysWhereItWas() {
        for (var width : new int[]{1280, 390}) {
            page.setViewportSize(width, 700);
            page.navigate("/admin/members");
            if (width < 768) {
                page.locator("#admin-menu-toggle").click();
            }
            // Opened one after another, the later ones at and past the lower edge; then closed from the scrolled end.
            for (var name : List.of("사이트", "게시판", "감사 기록", "감사 기록", "게시판")) {
                expectStays(width, name, menuGroup(name));
            }
            for (var name : List.of("감사 기록", "감사 기록", "관리자", "게시판")) {
                expectStays(width, name, menuGroup(name));
            }
            // A menu pressed: on its page it is at the same place, with the opened groups as they were.
            var boards = page.locator("#admin-menu a[href='/admin/boards']");
            if (!boards.isVisible()) { // The second round starts with the first one's groups open, and closed them.
                expectStays(width, "게시판", menuGroup("게시판"));
            }
            inSight(boards);
            var before = boards.boundingBox().y;
            boards.click();
            page.waitForURL("**/admin/boards");
            if (width < 768) {
                page.locator("#admin-menu-toggle").click();
            }
            assertThat(menuGroup("회원")).hasAttribute("aria-expanded", "true");
            assertThat(boards.boundingBox().y).as("게시판 관리 on its page at " + width).isCloseTo(before, within(1.0));
        }
    }

    private com.microsoft.playwright.Locator menuGroup(String name) {
        return page.locator("#admin-menu .nav-group button:has(.group-name:text-is('" + name + "'))");
    }

    /** At the nearest edge, clear of the search field, so that the click itself does not scroll. */
    private void inSight(com.microsoft.playwright.Locator item) {
        item.evaluate("item => item.scrollIntoView({ block: 'nearest' })");
    }

    private void expectStays(int width, String name, com.microsoft.playwright.Locator button) {
        inSight(button);
        var before = button.boundingBox().y;
        button.click();
        assertThat(button.boundingBox().y).as(name + " at " + width).isCloseTo(before, within(1.0));
    }

    @Test
    void aPinnedGroupStaysOpenAlsoInAnotherBrowserTab() {
        page.setViewportSize(1280, 700);
        page.navigate("/admin/members");
        var pin = page.getByLabel("차단 그룹 늘 펼치기");
        var inside = page.locator("#admin-menu a[href='/admin/ip-blocks']");
        assertThat(inside).isHidden();
        pin.click();
        assertThat(pin).hasAttribute("aria-pressed", "true");
        assertThat(inside).isVisible();
        screenshot("admin-menu-pinned");
        // Closed here, open again on the next page.
        menuGroup("차단").click();
        assertThat(inside).isHidden();
        var other = context.newPage();
        other.navigate("/admin/dashboard");
        assertThat(other.locator("#admin-menu a[href='/admin/ip-blocks']")).isVisible();
        other.getByLabel("차단 그룹 늘 펼치기").click();
        assertThat(other.getByLabel("차단 그룹 늘 펼치기")).hasAttribute("aria-pressed", "false");
        assertThat(other.locator("#admin-menu a[href='/admin/ip-blocks']")).isVisible();
        other.close();

        page.setViewportSize(360, 740);
        page.navigate("/admin/members");
        page.locator("#admin-menu-toggle").click();
        assertThat(pin).hasAttribute("aria-pressed", "false");
        pin.click();
        assertThat(pin).hasAttribute("aria-pressed", "true");
        assertThat(inside).isVisible();
        screenshot("admin-menu-pinned-phone");
        pin.click();
        assertThat(pin).hasAttribute("aria-pressed", "false");
    }

    @Test
    void theDashboardIsInTheHeaderAndOnAPhoneInTheMenu() {
        page.setViewportSize(1280, 700);
        page.navigate("/admin/security-logs");
        var button = page.locator("header .dashboard-link");
        var entry = page.locator("#admin-menu a[href='/admin/dashboard']");
        assertThat(button).not().hasAttribute("aria-current", "page");
        assertThat(entry).isHidden();
        assertThat(button.boundingBox().x).isLessThan(page.locator("header .menus-link").boundingBox().x);
        // The menu is scrolled down to 보안 로그 and stays there.
        var before = page.locator("#admin-menu").evaluate("menu => menu.scrollTop");
        button.click();
        page.waitForURL("**/admin/dashboard");
        assertThat(button).hasAttribute("aria-current", "page");
        assertThat(page.locator("#admin-menu").evaluate("menu => menu.scrollTop")).isEqualTo(before);
        screenshot("admin-dashboard-in-header");
        page.locator("#admin-menu-search").fill("대시보드");
        assertThat(entry).isVisible();

        page.setViewportSize(360, 740);
        page.reload();
        assertThat(button).isHidden();
        page.locator("#admin-menu-toggle").click();
        assertThat(entry).isVisible();
        assertThat(entry).hasAttribute("aria-current", "page");
    }

    @Test
    void theNameStandsBesideTheSignOutButtonWithBothSignInTimes() {
        for (int width : new int[] {1440, 1280}) {
            page.setViewportSize(width, 800);
            page.navigate("/admin/dashboard");
            assertThat(page.locator(".sign-in-times > span")).hasCount(2);
            assertThat(page.locator(".sign-in-times")).isVisible();
            var name = page.locator("header .user").boundingBox();
            var signOut = page.locator("form.logout").boundingBox();
            assertThat(signOut.x - (name.x + name.width)).as("gap at " + width).isBetween(0.0, 20.0);
            assertThat(name.y).isGreaterThanOrEqualTo(0);
            assertThat(name.y + name.height).isLessThanOrEqualTo(56);
            expectNoSidewaysScroll(page.url());
            screenshot("admin-header-sign-in-times-" + width);
        }
        // Narrower windows scroll a page of the same least width, so the times stay in sight there too.
        for (int width : new int[] {1200, 768}) {
            page.setViewportSize(width, 800);
            assertThat(page.locator(".sign-in-times")).isVisible();
            var brand = page.locator("header .brand").boundingBox();
            var actions = page.locator("header .brand + div").boundingBox();
            assertThat(actions.x).as("room beside the brand at " + width).isGreaterThan(brand.x + brand.width);
            screenshot("admin-header-sign-in-times-" + width);
        }
        page.setViewportSize(700, 800);
        assertThat(page.locator("header .admin-name")).isVisible();
        assertThat(page.locator(".sign-in-times")).isHidden();
    }

    @Test
    void theVersionStandsSmallBesideTheBrandOnEveryWidth() {
        for (int width : new int[] {1280, 390, 360}) {
            page.setViewportSize(width, 800);
            page.navigate("/admin/members");
            var version = page.locator("header .javaboard-version");
            assertThat(version).isVisible();
            var box = version.boundingBox();
            var brand = page.locator("header .brand").boundingBox();
            var actions = page.locator("header .brand + div").boundingBox();
            assertThat(box.y).as("top at " + width).isGreaterThanOrEqualTo(0);
            assertThat(box.y + box.height).as("above the brand's middle at " + width).isLessThan(brand.y + brand.height / 2 + 4);
            assertThat(box.x + box.width).as("room before the buttons at " + width).isLessThanOrEqualTo(actions.x);
            expectNoSidewaysScroll("admin-version-" + width);
            screenshot("admin-version-" + width);
        }
    }

    @Test
    void onAPhoneTheMenuOpensFromTheHeaderWithItsGroups() {
        page.setViewportSize(390, 800);
        page.navigate("/admin/members");
        var toggle = page.locator("#admin-menu-toggle");
        var menu = page.locator("#admin-menu");
        assertThat(menu).isHidden();
        expectNoSidewaysScroll("admin-phone-menu-closed");

        toggle.click();
        assertThat(toggle).hasAttribute("aria-expanded", "true");
        assertThat(menu.locator("a.active")).isInViewport();
        assertThat(menu.locator(".nav-group").first()).isVisible();
        assertThat((Boolean) menu.evaluate("box => box.scrollWidth <= box.clientWidth")).isTrue();
        expectNoSidewaysScroll("admin-phone-menu-open");
        screenshot("admin-phone-menu-open");

        page.keyboard().press("Escape");
        assertThat(menu).isHidden();
        assertThat(toggle).isFocused();

        // Closed on a phone, then the window gets wide: the menu shows and the button goes away.
        page.setViewportSize(1280, 800);
        assertThat(menu).isVisible();
        assertThat(toggle).isHidden();
    }

    @Test
    void theButtonsOfTheMemberAndBoardListsAreInSightOnALaptop() {
        if (userRepository.findByUsername("ui_cut_member").isEmpty()) {
            userRepository.save(new User("ui_cut_member", passwordEncoder.encode(PASSWORD)));
        }
        if (boardRepository.findByCode("ui_cut_board").isEmpty()) {
            var group = boardGroups.save(new BoardGroup("ui_cut", "버튼 그룹", 0, true));
            boardRepository.save(new com.javaboard.domain.board.Board(group, "ui_cut_board",
                    new com.javaboard.domain.board.BoardSettings("버튼 게시판", null, 15,
                            com.javaboard.domain.board.DeletedCommentDisplay.SHOW_TEXT, 0, true)));
        }
        page.setViewportSize(1280, 800);
        for (var list : new String[]{"members", "boards"}) {
            page.navigate("/admin/" + list);
            assertThat((Boolean) page.locator("td.admin-table-actions").first().evaluate("""
                    cell => { const box = cell.closest('[role=region]').getBoundingClientRect();
                              return [...cell.querySelectorAll('a, button')].every(button =>
                                  button.getBoundingClientRect().left >= box.left && button.getBoundingClientRect().right <= box.right); }"""))
                    .as(list + ": every button in sight").isTrue();
            screenshot("admin-" + list + "-buttons");
        }
    }

    @Test
    void aNarrowWindowScrollsSidewaysInsteadOfSqueezingTheContent() {
        page.setViewportSize(1000, 700);
        page.navigate("/admin/security-logs");
        assertThat(((Number) page.evaluate("document.querySelector('#content > div').getBoundingClientRect().width")).doubleValue())
                .isGreaterThanOrEqualTo(960);
        assertThat((Boolean) page.evaluate("document.documentElement.scrollWidth > document.documentElement.clientWidth")).isTrue();
        // The header stays as wide as the page, so scrolling right shows no gap beside it.
        assertThat(((Number) page.evaluate("document.querySelector('header').getBoundingClientRect().width")).intValue())
                .isEqualTo(((Number) page.evaluate("document.documentElement.scrollWidth")).intValue());
        // Phones keep the stacked layout without a minimum width.
        page.setViewportSize(360, 740);
        assertThat(page.locator("body")).hasCSS("min-width", "0px");
    }

    @Test
    void aFormDialogAsksBeforeItClosesOverChangesThatAreNotSaved() {
        boardGroups.save(new BoardGroup("dialog_group", "닫기 그룹", 0, true));
        page.navigate("/admin/boards");
        var asked = page.locator(".ask-box");
        var board = page.locator("#board-dialog");
        page.locator("#open-create").click();
        assertThat(board).isVisible();
        page.keyboard().press("Escape");
        assertThat(board).isHidden();
        assertThat(asked).hasCount(0);

        page.locator("#open-create").click();
        board.locator("input[name=name]").fill("쓰던 게시판");
        for (var close : new Runnable[]{() -> page.keyboard().press("Escape"),
                () -> board.locator("[data-close]").first().click()}) {
            close.run();
            assertThat(asked).containsText("저장하지 않은 내용이 있습니다. 저장하지 않고 닫을까요?");
            screenshot("admin-ask-box");
            // Escape answers the question only; the form stays open with what was typed.
            page.keyboard().press("Escape");
            assertThat(asked).hasCount(0);
            assertThat(board).isVisible();
            assertThat(board.locator("input[name=name]")).hasValue("쓰던 게시판");
        }
        page.keyboard().press("Escape");
        agree();
        assertThat(board).isHidden();
    }

    @Test
    void anAdministratorWhoMayOnlyLookSeesNoChangeButtonsAndLockedForms() {
        var viewer = adminUserRepository.save(new AdminUser(
                userRepository.save(new User("browser-viewer", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
        var key = String.valueOf(viewer.getId());
        for (var menu : java.util.List.of("member-groups", "bot-block")) {
            aclPolicies.save(com.javaboard.domain.security.AclPolicy.allow(com.javaboard.security.menu.AdminMenuAccess.RESOURCE_TYPE,
                    menu, com.javaboard.domain.security.AclPermission.READ, com.javaboard.domain.security.AclSubjectType.ADMIN, key));
        }
        try {
            page.locator("form.logout button[type=submit]").click();
            page.waitForURL("**/admin/login?logout");
            page.locator("#username").fill("browser-viewer");
            page.locator("#password").fill(PASSWORD);
            page.locator("button[type=submit]").click();
            page.waitForURL("**/admin/dashboard");

            page.navigate("/admin/member-groups");
            assertThat(page.locator(".group-row").first()).isVisible();
            assertThat(page.locator("#open-create")).isHidden();
            assertThat(page.locator(".group-row .edit-group").first()).isHidden();
            assertThat(page.locator(".group-row .delete-group").first()).isHidden();

            page.navigate("/admin/bot-block");
            var form = page.locator("#bot-block-form");
            assertThat(form.locator("textarea, input").first()).isDisabled();
            assertThat(form.locator("button[type=submit]")).isHidden();
            assertThat(form.locator("#add-recommended")).isHidden();
            // With the boxes locked, Tab stops at the question marks instead.
            assertThat(form.locator(".opt-ask").first()).isVisible();
            assertThat(form.locator(".opt-ask[tabindex]")).hasCount(0);
            screenshot("admin-read-only");
        } finally {
            jdbcTemplate.update("DELETE FROM acl_policies WHERE subject_type = 'ADMIN' AND subject_key = ?", key);
            adminUserRepository.delete(viewer);
            jdbcTemplate.update("UPDATE security_audit_logs SET user_id = NULL WHERE user_id = ?", viewer.getUser().getId());
            // Signing in earned points.
            jdbcTemplate.update("DELETE FROM point_histories WHERE user_id = ?", viewer.getUser().getId());
            userRepository.delete(viewer.getUser());
        }
    }

    /** The super administrators' own screens: H2 has no partitions, which the first says; the second lists this server's queues and jobs. */
    @Test
    void theDbPartitionAndSystemStatusScreensOpenFromTheMenu() {
        page.navigate("/admin/dashboard");
        openFromMenu("partitions");
        page.waitForURL("**/admin/partitions");
        assertThat(page.locator(".partition-empty")).isVisible();
        openFromMenu("system-status");
        page.waitForURL("**/admin/system-status");
        assertThat(page.locator(".status-queue").first()).isVisible();
        assertThat(page.locator(".status-job").first()).isVisible();
    }
}
