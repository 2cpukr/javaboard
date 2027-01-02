package com.javaboard.security.menu;

import com.jayway.jsonpath.JsonPath;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.settings.ScreenSettings;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A feature's own admin screen (ScreenSettings) saves its settings only, and those only super administrators decide are
 * neither shown nor changed there by the menu's other administrators.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ScreenSettingsSecurityTest extends WebIntegrationTest {

    private static final String MENU_ADMIN = "ownscreen-admin";
    private static final String SUPER_ADMIN = "ownscreen-super";
    private static final String PASSWORD = "OwnScreen!pass1";

    @BeforeAll
    void seed() {
        var admin = members().admin(MENU_ADMIN, PASSWORD, AdminRole.ADMIN);
        for (var menu : List.of("attendance", "mcp", "ai-answers", "emergency-alerts")) {
            for (var permission : List.of(AclPermission.READ, AclPermission.MANAGE)) {
                aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu, permission, AclSubjectType.ADMIN,
                        String.valueOf(admin.getId())));
            }
        }
        members().admin(SUPER_ADMIN, PASSWORD, AdminRole.SUPER_ADMIN);
    }

    @ParameterizedTest
    @CsvSource({"attendance, attendance.page_size, 21", "ai-answers, ai_answer.daily_limit, 301", "mcp, mcp.comment_max, 31",
            "emergency-alerts, alert.rate_limit_repeat_minutes, 31"})
    void aScreenSavesItsOwnSettingsAndNoOther(String screen, String key, String value) throws Exception {
        var path = "/api/admin/" + screen + "/settings";
        for (var other : List.of("mail.host", "site.title", "no.such.key")) {
            var refused = save(SUPER_ADMIN, path, "{\"" + key + "\":\"" + value + "\",\"" + other + "\":\"attacker.example\"}");
            assertThat(refused.statusCode()).as(other).isEqualTo(400);
            assertThat(refused.body()).contains(other);
        }
        assertThat(saved(key)).as("nothing of a refused request is saved").isNotEqualTo(List.of(value));

        siteSettings().keep(key);
        assertThat(save(SUPER_ADMIN, path, "{\"" + key + "\":\"" + value + "\"}").statusCode()).isEqualTo(204);
        assertThat(saved(key)).containsExactly(value);
    }

    @Test
    void everyWrongSettingOfAScreenIsToldAtOnce() throws Exception {
        var refused = save(SUPER_ADMIN, "/api/admin/attendance/settings",
                "{\"attendance.page_size\":\"0\",\"attendance.multiplier\":\"x\",\"attendance.streak_days\":\"5\"}");
        assertThat(refused.statusCode()).isEqualTo(400);
        Map<String, Object> errors = JsonPath.read(refused.body(), "$.errors");
        assertThat(errors).containsOnlyKeys("attendance.page_size", "attendance.multiplier");
    }

    @Test
    void onlySuperAdministratorsSeeAndDecideWhatAiAppsMayDo() throws Exception {
        assertThat(screen(SUPER_ADMIN, "/admin/mcp")).contains("id=\"mcp-settings\"", "mcp.guest_enabled", "mcp.allowed_app_hosts");
        assertThat(screen(MENU_ADMIN, "/admin/mcp")).contains("id=\"mcp-boards-form\"")
                .doesNotContain("id=\"mcp-settings\"", "mcp.guest_enabled", "mcp.allowed_app_hosts");
        var before = saved("mcp.guest_enabled");

        assertThat(save(MENU_ADMIN, "/api/admin/mcp/settings", "{\"mcp.guest_enabled\":\"true\"}").statusCode()).isEqualTo(403);

        assertThat(saved("mcp.guest_enabled")).isEqualTo(before);
    }

    @Test
    void aSecretIsNeverOnTheScreen() {
        var secret = SiteSettingDefinition.secret("own.secret", "비밀", Optional::of, "");
        assertThat(ScreenSettings.shown(secret, "real-value").settingValue()).isEqualTo(SiteSettingDefinition.SECRET_MASK);
        assertThat(ScreenSettings.shown(secret, "").settingValue()).isEmpty();
    }

    private HttpResponse<String> save(String username, String path, String values) throws Exception {
        return sendJson("PUT", path, username, PASSWORD, values);
    }

    private String screen(String username, String path) throws Exception {
        var response = send(request(path, username, PASSWORD).setHeader("Accept", "text/html"));
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private List<String> saved(String key) {
        return jdbcTemplate.queryForList("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, key);
    }
}
