package com.javaboard.security.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingScreenAccess;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The site settings menu does not open the settings that belong to another admin screen (SiteSettingDefinitions
 * .settingsPage): changing the mail server there would send every member's password reset mail through another server,
 * although the mail screen is for super administrators only. Nor does it show their values.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SettingScreenPermissionSecurityTest extends WebIntegrationTest {

    private static final String SETTINGS_ADMIN = "setscreen-admin";
    private static final String SUPER_ADMIN = "setscreen-super";
    private static final String PASSWORD = "SetScreen!pass1";

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private PasswordEncoder encoder;
    @Autowired private SiteSettingRegistry settings;
    @Autowired private SiteSettingRepository rows;
    @Autowired private AdminMenuRegistry menus;

    private AdminUser settingsAdmin;

    @BeforeAll
    void seed() {
        settingsAdmin = admin(SETTINGS_ADMIN, AdminRole.ADMIN);
        allow("settings");
        admin(SUPER_ADMIN, AdminRole.SUPER_ADMIN);
    }

    @ParameterizedTest
    @CsvSource({
            "mail.host, mail.attacker.example",
            "mail.site_url, https://attacker.example",
            "alert.rate_limit_repeat_minutes, 1440",
            "turnstile.enabled, false",
            "policy.privacy, 바꾼 방침"
    })
    void theSettingsMenuDoesNotChangeAnotherScreensSetting(String key, String value) throws Exception {
        var before = saved(key);

        assertThat(change(SETTINGS_ADMIN, key, value)).isEqualTo(403);

        assertThat(saved(key)).isEqualTo(before);
    }

    @Test
    void theScreensOwnMenuOrASuperAdministratorMayChangeIt() throws Exception {
        assertThat(change(SETTINGS_ADMIN, "footer.text", "")).as("no screen of its own").isEqualTo(200);
        assertThat(change(SUPER_ADMIN, "banner.stats_flush_seconds", "60")).isEqualTo(200);
        assertThat(change(SETTINGS_ADMIN, "banner.stats_flush_seconds", "60")).isEqualTo(403);

        allow("banners");

        assertThat(change(SETTINGS_ADMIN, "banner.stats_flush_seconds", "60")).isEqualTo(200);
    }

    @Test
    void anotherScreensValuesAreShownOnlyWithThatMenu() throws Exception {
        for (var path : List.of("/api/admin/settings", "/admin/settings")) {
            assertThat(body(SUPER_ADMIN, path)).as(path)
                    .contains("mail.host", "policy.privacy", "report.reasons", "footer.text", "site.icon");
            assertThat(body(SETTINGS_ADMIN, path)).as(path).contains("footer.text", "site.icon")
                    .doesNotContain("mail.host", "policy.privacy", "report.reasons");
        }
        assertThat(place(SETTINGS_ADMIN, "report.reasons")).isEqualTo(404);

        allow("reports", AclPermission.READ);

        assertThat(body(SETTINGS_ADMIN, "/api/admin/settings")).contains("report.reasons").doesNotContain("mail.host");
        assertThat(body(SETTINGS_ADMIN, "/admin/settings")).contains("report.reasons").doesNotContain("mail.host");
        // The reports screen links only to the screens this administrator may open (settings, not boards).
        assertThat(body(SETTINGS_ADMIN, "/admin/reports")).contains("/admin/settings#setting-report.messages")
                .doesNotContain("href=\"/admin/boards");
        assertThat(change(SETTINGS_ADMIN, "report.reasons", "욕설")).as("seeing is not changing").isEqualTo(403);
    }

    @Test
    void movingPassesTheSettingsNotShown() throws Exception {
        var keys = List.of("footer.top", "mail.host", "footer.links");
        var before = keys.stream().map(key -> rows.findById(key).orElseThrow()).toList();
        var group = before.getFirst().getGroupId();
        try {
            putFirst(keys, group);

            assertThat(place(SETTINGS_ADMIN, "footer.links")).isEqualTo(204);

            assertThat(body(SETTINGS_ADMIN, "/admin/settings"))
                    .satisfies(inOrder("data-key=\"footer.links\"", "data-key=\"footer.top\""));
        } finally {
            before.forEach(old -> place(old.getSettingKey(), old.getGroupId(), old.getSortOrder()));
        }
    }

    private void putFirst(List<String> keys, Long group) {
        for (int index = 0; index < keys.size(); index++) {
            place(keys.get(index), group, index - keys.size());
        }
    }

    private void place(String key, Long group, int order) {
        var row = rows.findById(key).orElseThrow();
        row.placeIn(group, order);
        rows.save(row);
    }

    @Test
    void everySettingsScreenIsAKnownMenu() {
        assertThat(settings.all()).allSatisfy(definition -> settings.page(definition.key()).ifPresent(page ->
                assertThat(menus.find(SettingScreenAccess.menuOf(page))).as(definition.key() + " " + page).isPresent()));
    }

    private String body(String username, String path) throws Exception {
        var accept = path.startsWith("/api/") ? "application/json" : "text/html";
        var response = send(request(path, username, PASSWORD).setHeader("Accept", accept));
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private int place(String username, String key) throws Exception {
        return sendJson("PATCH", "/api/admin/settings/" + key + "/place", username, PASSWORD, "{\"direction\":\"UP\"}")
                .statusCode();
    }

    private int change(String username, String key, String value) throws Exception {
        return sendJson("PUT", "/api/admin/settings", username, PASSWORD, """
                {"settingKey":"%s","settingValue":"%s"}""".formatted(key, value)).statusCode();
    }

    private List<String> saved(String key) {
        return jdbcTemplate.queryForList("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, key);
    }

    private AdminUser admin(String username, AdminRole role) {
        return admins.save(new AdminUser(users.save(new User(username, encoder.encode(PASSWORD))), role));
    }

    private void allow(String menu) {
        allow(menu, AclPermission.READ, AclPermission.MANAGE);
    }

    private void allow(String menu, AclPermission... permissions) {
        for (var permission : permissions) {
            aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu, permission, AclSubjectType.ADMIN,
                    String.valueOf(settingsAdmin.getId())));
        }
    }
}
