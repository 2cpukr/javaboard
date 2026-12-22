package com.javaboard.security.menu;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: an administrator given every menu still does not decide how administrators sign in (second step required)
 * nor where members' app sign-ins end (whoever receives them there signs in as the member): super administrators do.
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
            "app.sign_in_callback, https://attacker.example/auth, javaboard://auth"
    })
    void onlySuperAdministratorsChangeThem(String key, String refused, String usual) throws Exception {
        assertThat(change(SUPER_ADMIN, key, usual)).isEqualTo(200);

        assertThat(change(ADMIN, key, refused)).isEqualTo(403);

        assertThat(saved(key)).containsExactly(usual);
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
