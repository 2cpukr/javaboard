package com.javaboard.security.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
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
 * Security: an administrator given every menu still neither sees nor changes the settings that protect the site, keep
 * its records, open it to outside apps or delete what does not come back (user decision 2026-12-23): super
 * administrators do.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SecuritySettingPermissionSecurityTest extends WebIntegrationTest {

    private static final String ADMIN = "secset-admin";
    private static final String SUPER_ADMIN = "secset-super";
    private static final String PASSWORD = "SecSet!pass1";

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private PasswordEncoder encoder;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(admin(ADMIN, AdminRole.ADMIN));
        admin(SUPER_ADMIN, AdminRole.SUPER_ADMIN);
    }

    @ParameterizedTest
    @CsvSource({
            "security.admin_otp_required, false, false",
            "app.sign_in_callback, https://attacker.example/auth, javaboard://auth",
            "app.android_package, kr.attacker.app, kr.example.app",
            "login.max_failures_per_account, 1000, 30",
            "login.username_taken_max, 1000, 10",
            "web.rate_block_minutes, 0, 5",
            "log.audit_retention_months, 12, 24",
            "member.purge_after_days, 1, 30"
    })
    void onlySuperAdministratorsChangeThem(String key, String refused, String usual) throws Exception {
        siteSettings().keep(key);
        assertThat(change(SUPER_ADMIN, key, usual)).isEqualTo(200);

        assertThat(change(ADMIN, key, refused)).isEqualTo(403);
        assertThat(sendJson("PUT", "/api/admin/settings/values", ADMIN, PASSWORD, """
                {"settings":[{"settingKey":"footer.text","settingValue":""},{"settingKey":"%s","settingValue":"%s"}]}"""
                .formatted(key, refused)).statusCode()).as("among others").isEqualTo(403);

        assertThat(saved(key)).containsExactly(usual);
    }

    /** One of each: a whole group, and the single settings of groups that stay open. */
    @Test
    void onlySuperAdministratorsSeeThem() throws Exception {
        var hidden = new String[]{"login.max_failures_per_ip", "security.admin_otp_required", "web.rate_limits",
                "mail.daily_alert", "mcp.member_enabled", "log.audit_retention_months", "alert.sign_in_failures",
                "db.statement_timeout_seconds", "app.login_keep_days", "app.sign_in_callback", "member.purge_after_days",
                "member.unverified_purge_days", "member.idle_months", "member.idle_months_writer",
                "message.retention_months", "board.inquiry_lookup_failures"};
        for (var path : List.of("/api/admin/settings", "/admin/settings")) {
            assertThat(page(SUPER_ADMIN, path)).as(path).contains(hidden).contains("footer.text", "app.maintenance");
            assertThat(page(ADMIN, path)).as(path).doesNotContain(hidden).contains("footer.text", "app.maintenance");
        }
    }

    /** Other screens do not send them to settings they would not find; what the limits are stays readable. */
    @Test
    void otherScreensLinkToThemOnlyForSuperAdministrators() throws Exception {
        assertThat(page(SUPER_ADMIN, "/admin/rate-limits")).contains("id=\"throttle-settings\"");
        assertThat(page(ADMIN, "/admin/rate-limits")).contains("지금 적용 중인 스로틀링").doesNotContain("id=\"throttle-settings\"");
        assertThat(page(SUPER_ADMIN, "/admin/mcp")).contains("/admin/settings#");
        assertThat(page(ADMIN, "/admin/mcp")).contains("최고 관리자가 정합니다").doesNotContain("id=\"mcp-settings\"", "/admin/settings#");
    }

    private String page(String username, String path) throws Exception {
        var response = send(request(path, username, PASSWORD)
                .setHeader("Accept", path.startsWith("/api/") ? "application/json" : "text/html"));
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        return response.body();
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
}
