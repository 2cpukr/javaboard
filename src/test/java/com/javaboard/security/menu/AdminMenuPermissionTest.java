package com.javaboard.security.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;

import java.util.List;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Admin menus per administrator: with no rules an administrator (ADMIN) gets only the dashboard, READ opens a menu's
 * pages and reads, MANAGE also its changes, and the sidebar shows only the menus they may open. Only super
 * administrators set the levels, and they always have every menu.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminMenuPermissionTest extends WebIntegrationTest {

    private static final String PASSWORD = "Menu!pass1";
    private static final String SETTING = """
            {"settingKey":"footer.text","settingValue":"x"}
            """;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminMenuRegistry registry;

    @Autowired
    private AdminMenuAccess menuAccess;

    @Autowired
    private ApplicationContext context;

    private AdminUser plain;
    private AdminUser reader;
    private AdminUser superAdmin;

    @BeforeAll
    void seedAccounts() {
        plain = admin("menu-plain", AdminRole.ADMIN);
        reader = admin("menu-reader", AdminRole.ADMIN);
        superAdmin = admin("menu-super", AdminRole.SUPER_ADMIN);
        admin("menu-granted", AdminRole.ADMIN);
        grantAllAdminMenus(adminUserRepository.findByUser_Id(userRepository.findByUsername("menu-granted")
                .orElseThrow().getId()).orElseThrow());
    }

    /** The setting saved here goes back to its seeded value (other classes in this context read it). */
    @AfterEach
    void restoreTestSetting() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '' WHERE setting_key = 'footer.text'");
    }

    private AdminUser admin(String username, AdminRole role) {
        return adminUserRepository.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))), role));
    }

    private int getStatus(String username, String path) throws Exception {
        return send(request(path, username, PASSWORD)).statusCode();
    }

    private String permissionsPath(AdminUser admin) {
        return "/api/admin/users/" + admin.getId() + "/menu-permissions";
    }

    private String dashboardOf(String username) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        return get(client, "/admin/dashboard").body();
    }

    @Test
    void withoutRulesAnAdministratorGetsOnlyTheDashboard() throws Exception {
        var dashboard = dashboardOf("menu-plain");
        assertThat(dashboard).contains("href=\"/admin/dashboard\"", "id=\"no-menus\"")
                .doesNotContain("id=\"recent-logs\"");
        // The addresses themselves are refused too (AdminRefusalTest).
        assertThat(registry.grantable()).hasSizeGreaterThan(20)
                .allSatisfy(menu -> assertThat(dashboard).doesNotContain("href=\"/admin/" + menu.key() + "\""));
    }

    @Test
    void theFileSizeNoteOfABoardLinksToTheSettingOnlyForThoseWhoSeeTheSettings() throws Exception {
        var boardsOnly = admin("menu-boards", AdminRole.ADMIN);
        for (var both : List.of(false, true)) {
            assertThat(sendJson("PUT", permissionsPath(boardsOnly), "menu-super", PASSWORD,
                    "{\"menus\":{\"boards\":\"MANAGE\",\"settings\":\"" + (both ? "READ" : "NONE") + "\"}}").statusCode()).isEqualTo(200);
            var client = browser();
            login(client, "menu-boards", PASSWORD);
            var boards = get(client, "/admin/boards").body();
            assertThat(boards).contains("까지만 받습니다.");
            assertThat(boards.contains("/admin/settings#setting-attachment.max_file_mb")).isEqualTo(both);
            assertThat(boards.contains("최고 관리자에게 사이트 설정의 첨부·이미지에서")).isEqualTo(!both);
        }
    }

    @Test
    void readOpensAMenuAndManageAlsoItsChanges() throws Exception {
        var saved = sendJson("PUT", permissionsPath(reader), "menu-super", PASSWORD, """
                {"menus":{"settings":"READ","members":"NONE"}}
                """);
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(saved.body(), "$.menus[?(@.key=='settings')].level")).containsExactly("READ");
        assertThat(JsonPath.<List<String>>read(saved.body(), "$.menus[?(@.key=='members')].level")).containsExactly("NONE");
        var audit = lastAudit("ADMIN_PERMISSION_UPDATE");
        assertThat(audit.get("target_id")).isEqualTo(String.valueOf(reader.getId()));
        assertThat(audit.get("detail")).isEqualTo("username=menu-super, menus=settings:READ");
        assertThat(((Number) audit.get("admin_user_id")).longValue()).isEqualTo(superAdmin.getId());

        assertThat(getStatus("menu-reader", "/api/admin/settings")).isEqualTo(200);
        assertThat(sendJson("PUT", "/api/admin/settings", "menu-reader", PASSWORD, SETTING).statusCode()).isEqualTo(403);
        assertThat(dashboardOf("menu-reader")).contains("href=\"/admin/settings\"")
                .doesNotContain("href=\"/admin/members\"", "id=\"visit-chart\"", "id=\"recent-logs\"", "id=\"no-menus\"");
        // Any menu is one, also one that has nothing on the dashboard.
        assertThat(sendJson("PUT", permissionsPath(reader), "menu-super", PASSWORD, """
                {"menus":{"settings":"NONE","reports":"MANAGE"}}
                """).statusCode()).isEqualTo(200);
        assertThat(dashboardOf("menu-reader")).contains("href=\"/admin/reports\"").doesNotContain("id=\"no-menus\"");

        assertThat(sendJson("PUT", permissionsPath(reader), "menu-super", PASSWORD, """
                {"menus":{"settings":"MANAGE"}}
                """).statusCode()).isEqualTo(200);
        assertThat(sendJson("PUT", "/api/admin/settings", "menu-reader", PASSWORD, SETTING).statusCode()).isEqualTo(200);

        assertThat(sendJson("PUT", permissionsPath(reader), "menu-super", PASSWORD, "{\"menus\":{}}").statusCode())
                .isEqualTo(200);
        assertThat(getStatus("menu-reader", "/api/admin/settings")).isEqualTo(403);
        assertThat(lastAudit("ADMIN_PERMISSION_UPDATE").get("detail")).isEqualTo("username=menu-super, menus=");
    }

    @Test
    void onlySuperAdministratorsSetLevelsAndTheyAlwaysHaveEveryMenu() throws Exception {
        assertThat(getStatus("menu-super", "/api/admin/settings")).isEqualTo(200);
        assertThat(sendJson("PUT", "/api/admin/settings", "menu-super", PASSWORD, SETTING).statusCode()).isEqualTo(200);

        var view = send(request(permissionsPath(plain), "menu-super", PASSWORD));
        assertThat(view.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(view.body(), "$.menus[*].key"))
                .containsExactlyElementsOf(registry.grantable().stream().map(AdminMenuRegistry.Menu::key).toList())
                .doesNotContain("dashboard");

        // An administrator with every menu still may not see or set levels; that is the super administrators' job.
        assertThat(getStatus("menu-granted", permissionsPath(plain))).isEqualTo(403);
        assertThat(sendJson("PUT", permissionsPath(plain), "menu-granted", PASSWORD, "{\"menus\":{}}").statusCode())
                .isEqualTo(403);

        assertThat(getStatus("menu-super", permissionsPath(superAdmin))).isEqualTo(400);
        assertThat(sendJson("PUT", permissionsPath(plain), "menu-super", PASSWORD, """
                {"menus":{"nope":"READ"}}
                """).statusCode()).isEqualTo(400);
        assertThat(sendJson("PUT", permissionsPath(plain), "menu-super", PASSWORD, """
                {"menus":{"dashboard":"READ"}}
                """).statusCode()).isEqualTo(400);
        assertThat(sendJson("PUT", permissionsPath(plain), "menu-super", PASSWORD, """
                {"menus":{"settings":"OWNER"}}
                """).statusCode()).isEqualTo(400);
        assertThat(getStatus("menu-super", "/api/admin/users/999999/menu-permissions")).isEqualTo(404);
        assertThat(getStatus("menu-plain", "/api/admin/settings")).as("refused saves change nothing").isEqualTo(403);
    }

    @Test
    void savingLevelsKeepsDenyRulesAndDeletingAnAdministratorDropsTheirRules() throws Exception {
        var denied = admin("menu-denied", AdminRole.ADMIN);
        var subjectKey = String.valueOf(denied.getId());
        for (var permission : AdminMenuLevel.MANAGE.permissions()) {
            aclPolicyRepository.save(new AclPolicy(AdminMenuAccess.RESOURCE_TYPE, "settings", permission,
                    AclSubjectType.ADMIN, subjectKey, AclEffect.DENY, 10));
        }
        var saved = sendJson("PUT", permissionsPath(denied), "menu-super", PASSWORD, """
                {"menus":{"settings":"MANAGE","members":"READ"}}
                """);
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(saved.body(), "$.hiddenRules")).isEqualTo(2);
        assertThat(getStatus("menu-denied", "/api/admin/settings")).as("the DENY rules survived the save").isEqualTo(403);
        assertThat(sendJson("PUT", "/api/admin/settings", "menu-denied", PASSWORD, SETTING).statusCode()).isEqualTo(403);
        var client = browser();
        login(client, "menu-denied", PASSWORD);
        assertThat(get(client, "/admin/members").statusCode()).as("the other level was saved").isEqualTo(200);

        assertThat(sendJson("DELETE", "/api/admin/users/" + subjectKey, "menu-super", PASSWORD, "").statusCode())
                .isEqualTo(204);
        assertThat(aclPolicyRepository.findByResourceTypeAndSubjectTypeAndSubjectKey(AdminMenuAccess.RESOURCE_TYPE,
                AclSubjectType.ADMIN, subjectKey)).isEmpty();
    }

    @Test
    void anUnknownMenuKeyFailsInsteadOfQuietlyDenying() {
        assertThat(registry.label("settings")).isEqualTo("사이트 설정");
        assertThatThrownBy(() -> registry.label("setings")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> menuAccess.canRead("setings")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theShownLevelIsWhatRequestsGet() {
        assertThat(AdminMenuLevel.of(List.of(AclPermission.READ, AclPermission.MANAGE))).isEqualTo(AdminMenuLevel.MANAGE);
        assertThat(AdminMenuLevel.of(List.of(AclPermission.READ))).isEqualTo(AdminMenuLevel.READ);
        assertThat(AdminMenuLevel.of(List.of(AclPermission.MANAGE))).as("cannot open the menu").isEqualTo(AdminMenuLevel.NONE);
        assertThat(AdminMenuLevel.of(List.of())).isEqualTo(AdminMenuLevel.NONE);
    }

    @Test
    void everyAdminControllerSaysWhichMenuItBelongsTo() {
        var unchecked = context.getBeansWithAnnotation(Controller.class).values().stream()
                .map(ClassUtils::getUserClass)
                .filter(type -> type.getPackageName().startsWith("com.javaboard.controller.admin"))
                .filter(type -> !type.getPackageName().endsWith(".login"))
                .filter(type -> AnnotatedElementUtils.findMergedAnnotation(type, AdminMenu.class) == null)
                .map(Class::getName).toList();
        assertThat(unchecked).isEmpty();
        assertThat(registry.openToEveryAdmin("dashboard")).isTrue();
        assertThat(registry.grantable()).extracting(AdminMenuRegistry.Menu::key)
                .as("the menus the V5 seed granted are real menus")
                .contains("audit-logs", "member-groups", "members", "policies", "settings", "users", "withdrawn-members");
        assertThat(registry.grantable()).allMatch(menu -> !menu.label().isBlank());
    }
}
