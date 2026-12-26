package com.javaboard.browser;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.otp.TotpCodes;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.SelectOption;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** Administrators: added, appointed, their OTP and their menus. */
@BrowserTest
class AdminAccountsBrowserTest extends AdminBrowserTestSupport {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TotpCodes totp;

    @Autowired
    private ApplicationEventPublisher events;

    @Test
    void aSuperAdminAddsEditsAndDeletesAnAdministrator() {
        page.navigate("/admin/users");

        // A super administrator cannot leave OTP out, so their own dialog does not offer it.
        adminRow(SUPER_ADMIN).locator(".edit-user").click();
        assertThat(page.locator("#edit-dialog input[name=nickname]")).isFocused();
        assertThat(page.locator("#edit-dialog input[name=otpExempt]")).isHidden();
        page.keyboard().press("Escape");

        page.locator("#open-create").click();
        var create = page.locator("#create-dialog");
        create.locator("input[name=username]").fill("browser-admin");
        create.locator("input[name=nickname]").fill("브라우저관리자");
        create.locator("input[name=email]").fill("browser-admin@example.com");
        create.locator("input[name=password]").fill(PASSWORD);
        page.locator("#create-submit").click();
        expectNotice("관리자 'browser-admin' 계정을 추가했습니다.");

        adminRow("browser-admin").locator(".edit-user").click();
        var edit = page.locator("#edit-dialog");
        assertThat(edit.locator("input[name=nickname]")).hasValue("브라우저관리자");
        assertThat(edit.locator("input[name=email]")).hasValue("browser-admin@example.com");
        edit.locator("input[name=email]").fill("browser-admin2@example.com");
        edit.locator("input[name=password]").fill("N3w!password");
        edit.locator("input[name=passwordConfirm]").fill("N3w!different");
        page.locator("#edit-submit").click();
        // Checked in the page before anything is sent.
        assertThat(page.locator("#edit-errors")).containsText("새 비밀번호와 확인 값이 일치하지 않습니다.");

        edit.locator("input[name=password]").fill("");
        edit.locator("input[name=passwordConfirm]").fill("");
        page.locator("#edit-submit").click();
        expectNotice("관리자 'browser-admin' 계정 정보를 수정했습니다.");
        assertThat(adminRow("browser-admin")).containsText("browser-admin2@example.com");

        // 역할·활성: off, then the row says 비활성.
        screenshot("admin-standing-list-before");
        adminRow("browser-admin").locator(".edit-standing").click();
        var standing = page.locator("#standing-dialog");
        assertThat(standing.locator("#standing-name")).hasText("browser-admin");
        assertThat(standing.locator("input[name=role][value=ADMIN]")).isChecked();
        assertThat(standing.locator("input[name=active]")).isChecked();
        standing.locator("input[name=active]").uncheck();
        screenshot("admin-standing-dialog");
        page.locator("#standing-submit").click();
        expectNotice("관리자 'browser-admin'의 역할·활성을 바꿨습니다.");
        assertThat(adminRow("browser-admin").locator(".active-badge")).hasText("비활성");
        screenshot("admin-standing-list-after");

        adminRow("browser-admin").locator(".delete-user").click();
        page.locator("#delete-confirm").click();
        expectNotice("관리자 'browser-admin' 계정을 삭제했습니다.");
        assertThat(page.locator("tr.admin-user-row:has(.username:text-is('browser-admin'))")).hasCount(0);
    }

    @Test
    void aSuperAdminAppointsAMemberWithoutOtpAndDismissesThem() {
        if (userRepository.findByUsername("browser-appointee").isEmpty()) {
            members().member("browser-appointee", PASSWORD, "지정될회원");
        }
        page.navigate("/admin/users");

        page.locator("#open-appoint").click();
        var appoint = page.locator("#appoint-dialog");
        appoint.locator("input[name=nickname]").fill("지정될회원");
        appoint.locator("input[name=nickname]").press("Enter");
        assertThat(appoint.locator(".name-chip span")).hasText("지정될회원");
        assertThat(page.locator("#appoint-errors")).isHidden();
        appoint.locator("input[name=otpExempt]").check();
        page.locator("#appoint-submit").click();
        expectNotice("회원 '지정될회원'을(를) 관리자로 지정했습니다. 맡길 메뉴를 골라 저장하세요.");
        // Their menus are asked for at once, as they have none yet; a page loaded again does not ask twice.
        assertThat(page.locator("#permission-dialog")).isVisible();
        assertThat(page.locator("#permission-username")).hasText("browser-appointee");
        assertThat(allLevels("모든 메뉴", "없음")).hasAttribute("aria-pressed", "true");
        page.keyboard().press("Escape");
        page.reload();
        assertThat(page.locator("#permission-dialog")).isHidden();
        assertThat(adminRow("browser-appointee").locator(".kind-badge")).hasText("지정");
        assertThat(adminRow("browser-appointee").locator(".otp-exempt-badge")).isVisible();

        // The edit dialog shows the choice and turns it off.
        adminRow("browser-appointee").locator(".edit-user").click();
        var edit = page.locator("#edit-dialog");
        assertThat(edit.locator("input[name=otpExempt]")).isChecked();
        assertThat(edit.locator("input[name=nickname]")).hasValue("지정될회원");
        edit.locator("input[name=nickname]").fill("지정된관리자");
        edit.locator("input[name=email]").fill("browser-appointee@example.com");
        edit.locator("input[name=otpExempt]").uncheck();
        page.locator("#edit-submit").click();
        expectNotice("관리자 'browser-appointee' 계정 정보를 수정했습니다.");
        assertThat(adminRow("browser-appointee").locator(".otp-exempt-badge")).hasCount(0);

        adminRow("browser-appointee").locator(".dismiss-user").click();
        page.locator("#dismiss-confirm").click();
        expectNotice("'browser-appointee' 계정의 관리자를 해제했습니다. 회원으로는 그대로 활동합니다.");
        assertThat(page.locator("tr.admin-user-row:has(.username:text-is('browser-appointee'))")).hasCount(0);
    }

    @Test
    void anAdministratorSetsUpOtpFromTheHeaderAndASuperAdminResetsIt() {
        try {
            page.locator("a.otp-link").click();
            page.waitForURL("**/admin/otp#otp-app");
            assertThat(page.locator("#otp-state")).hasText("사용 안 함");
            assertThat(page.locator(".otp-qr img")).isVisible();
            var secret = page.locator(".otp-secret").textContent().replace(" ", "");
            page.locator("#code").fill(totp.code(secret, com.javaboard.security.otp.TotpCodes.step(java.time.Instant.now())));
            page.locator("#otp-enable button[type=submit]").click();
            assertThat(page.locator("#otp-state")).hasText("OTP 사용 중");
            assertThat(page.locator("#otp-lost")).containsText("2단계 인증 초기화");
            screenshot("admin-otp-on");

            page.navigate("/admin/users");
            adminRow(SUPER_ADMIN).locator(".reset-otp").click();
            assertThat(page.locator("#reset-otp-username")).hasText(SUPER_ADMIN);
            page.locator("#reset-otp-confirm").click();
            expectNotice("관리자 '" + SUPER_ADMIN + "' 계정의 2단계 인증을 초기화했습니다.");
            assertThat(adminRow(SUPER_ADMIN).locator(".otp-badge")).hasCount(0);
        } finally {
            jdbcTemplate.update("UPDATE users SET totp_enabled = FALSE, totp_secret_enc = NULL, totp_last_step = NULL WHERE username = ?",
                    SUPER_ADMIN);
        }
    }

    @Test
    void superAdministratorsGroupTheMenusAndSetEachAdministratorsMenusInThoseGroups() {
        var places = jdbcTemplate.queryForList("SELECT menu_key, group_id, sort_order FROM admin_menu_positions");
        var target = userRepository.findByUsername("browser-menu-admin").map(user -> adminUserRepository
                .findByUser_Id(user.getId()).orElseThrow()).orElseGet(() -> adminUserRepository.save(new AdminUser(
                userRepository.save(new User("browser-menu-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        if (userRepository.findByUsername("browser-menu-second").isEmpty()) {
            members().admin("browser-menu-second", PASSWORD, AdminRole.ADMIN);
        }
        var second = adminUserRepository.findByUser_Id(
                userRepository.findByUsername("browser-menu-second").orElseThrow().getId()).orElseThrow();
        try {
            page.navigate("/admin/menus");
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] a[href='/admin/menus']")).hasAttribute("aria-current", "page");
            page.locator("#new-group").click();
            page.locator("#group-form input[name=name]").fill("브라우저 메뉴");
            page.locator("#group-submit").click();
            expectNotice("그룹 '브라우저 메뉴'을(를) 추가했습니다.");

            menuAction(".menu-row[data-key='search-stats']", "브라우저 메뉴");
            expectNotice("메뉴 '검색어 통계'을(를) '브라우저 메뉴'(으)로 옮겼습니다.");
            assertThat(page.locator("section[data-group-name='브라우저 메뉴'] .menu-row[data-key='search-stats']")).isVisible();
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li.nav-group:not(.help-group)").last()).hasText("브라우저 메뉴");
            // Group headings stay readable on the light sidebar (slate-500 on the page colour; the exact colour is the theme's).
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li.nav-group:not(.help-group)").last())
                    .hasClass(java.util.regex.Pattern.compile("\\btext-slate-500\\b"));
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li:not(.help-link) > a").last()).hasAttribute("href", "/admin/search-stats");

            menuAction("section[data-group-name='브라우저 메뉴'] .menu-card-head", "앞으로");
            expectNotice("그룹 '브라우저 메뉴'의 순서를 바꿨습니다.");
            // Moved up, the group is no longer last: the sidebar ends with a menu of another group (whichever is last
            // there, so adding a menu does not break this).
            assertThat(page.locator("nav[aria-label='관리자 메뉴'] li:not(.help-link) > a").last()).not().hasAttribute("href", "/admin/search-stats");

            // 관리자 관리: the menus of the administrator, set a whole group at once.
            page.navigate("/admin/users");
            page.locator(".menu-permissions[data-username='browser-menu-admin']").click();
            assertThat(page.locator("#permission-dialog")).isVisible();
            assertThat(menuLevel("menus")).hasCount(0);
            assertThat(allLevels("모든 메뉴", "없음")).hasAttribute("aria-pressed", "true");
            allLevels("회원 전체", "보기").click();
            assertThat(menuLevel("member-groups")).hasValue("READ");
            assertThat(allLevels("회원 전체", "보기")).hasAttribute("aria-pressed", "true");
            assertThat(allLevels("모든 메뉴", "없음")).hasAttribute("aria-pressed", "false");
            page.locator("#permission-submit").click();
            expectNotice("관리자 'browser-menu-admin'의 메뉴 권한을 저장했습니다.");
            page.locator(".menu-permissions[data-username='browser-menu-admin']").click();
            assertThat(menuLevel("members")).hasValue("READ");
            assertThat(menuLevel("settings")).hasValue("NONE");
            // One menu differs: the group has no level of its own any more.
            page.locator("[role=radiogroup][aria-label='회원 관리'] label").getByText("관리").click();
            assertThat(menuLevel("members")).hasValue("MANAGE");
            assertThat(allLevels("회원 전체", "보기")).hasAttribute("aria-pressed", "false");
            screenshot("admin-menu-permissions");
            page.keyboard().press("Escape");

            // Another administrator with the same menus, then every menu at once.
            page.locator(".menu-permissions[data-username='browser-menu-second']").click();
            assertThat(menuLevel("members")).hasValue("NONE");
            page.locator("#permission-copy").selectOption(
                    new com.microsoft.playwright.options.SelectOption().setLabel("browser-menu-admin"));
            assertThat(menuLevel("members")).hasValue("READ");
            page.locator("#permission-submit").click();
            expectNotice("관리자 'browser-menu-second'의 메뉴 권한을 저장했습니다.");
            page.locator(".menu-permissions[data-username='browser-menu-second']").click();
            assertThat(menuLevel("member-groups")).hasValue("READ");
            allLevels("모든 메뉴", "관리").click();
            assertThat(page.locator(".menu-level:checked:not([value=MANAGE])")).hasCount(0);
            assertThat(allLevels("회원 전체", "관리")).hasAttribute("aria-pressed", "true");
        } finally {
            for (var place : places) {
                jdbcTemplate.update("UPDATE admin_menu_positions SET group_id = ?, sort_order = ? WHERE menu_key = ?",
                        place.get("group_id"), place.get("sort_order"), place.get("menu_key"));
            }
            jdbcTemplate.update("DELETE FROM admin_menu_groups WHERE name = '브라우저 메뉴'");
            jdbcTemplate.update("DELETE FROM acl_policies WHERE subject_type = 'ADMIN' AND subject_key IN (?, ?)",
                    String.valueOf(target.getId()), String.valueOf(second.getId()));
            events.publishEvent(new com.javaboard.service.admin.menu.AdminMenuLayoutChangedEvent());
        }
    }

    /** The chosen level of a menu in the permission dialog. */
    private Locator menuLevel(String key) {
        return page.locator("input[name='level-" + key + "']:checked");
    }

    /** Presses ⋯ of a menu or group on 메뉴 관리, then what it offers. */
    private void menuAction(String selector, String label) {
        page.locator(selector + " .menu-more").click();
        page.locator("#menu-actions button:text-is('" + label + "')").click();
    }

    /** The button that sets all menus, or a group's, to a level. */
    private Locator allLevels(String of, String level) {
        return page.locator("#permission-dialog [role=group][aria-label='" + of + "'] button:text-is('" + level + "')");
    }

    private Locator adminRow(String username) {
        return page.locator("tr.admin-user-row:has(.username:text-is('" + username + "'))");
    }
}
