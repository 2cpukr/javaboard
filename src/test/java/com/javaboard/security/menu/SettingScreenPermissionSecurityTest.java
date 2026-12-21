package com.javaboard.security.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The site settings menu does not open the settings that belong to another admin screen (SiteSettingDefinitions
 * .settingsPage): changing the mail server there would send every member's password reset mail through another server,
 * although the mail screen is for super administrators only.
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
    void everySettingsScreenIsAKnownMenu() {
        assertThat(settings.all()).allSatisfy(definition -> settings.page(definition.key()).ifPresent(page ->
                assertThat(menus.find(SettingScreenAccess.menuOf(page))).as(definition.key() + " " + page).isPresent()));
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
        for (var permission : List.of(AclPermission.READ, AclPermission.MANAGE)) {
            aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu, permission, AclSubjectType.ADMIN,
                    String.valueOf(settingsAdmin.getId())));
        }
    }
}
