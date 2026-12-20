package com.javaboard.controller.member;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.NicknameLengthLimit;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The nickname length is a site setting (default 30): sign-up, administrators and the app follow it, and a nickname
 * that was longer before stays until it is changed. Usernames start "nicklen-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NicknameLengthTest extends WebIntegrationTest {

    private static final String PASSWORD = "Nicklen!pass1";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserProfileRepository profiles;
    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private NicknameLengthLimit limit;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("nicklen-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @AfterEach
    void reset() {
        setLimit(NicknameLengthLimit.DEFAULT);
    }

    @Test
    void thirtyCharactersByDefaultOnTheSignUpPageAndInTheApp() throws Exception {
        var page = send(htmlRequest("/register").GET());
        assertThat(page.body()).contains("2~30자");
        assertThat(send(request("/api/v1/app")).body()).contains("\"maxNicknameLength\":30");

        var refused = submitForm(browser(), "/register", "/register",
                signUpFields("nicklen-long", PASSWORD, "가".repeat(31), "nicklen-long@example.com"));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("닉네임은 2~30자여야 합니다.");
        assertThat(userRepository.findByUsername("nicklen-long")).isEmpty();
    }

    @Test
    void administratorsChangeTheLimitAndEveryWayFollowsIt() throws Exception {
        setLimit(40);
        assertThat(send(htmlRequest("/register").GET()).body()).contains("2~40자");
        var created = sendJson("POST", "/api/admin/members", "nicklen-admin", PASSWORD,
                "{\"username\":\"nicklen-forty\",\"password\":\"S3cure!pass\",\"email\":\"nicklen-forty@example.com\",\"nickname\":\""
                        + "나".repeat(40) + "\"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);

        setLimit(10);
        var tooLong = sendJson("POST", "/api/admin/members", "nicklen-admin", PASSWORD,
                "{\"username\":\"nicklen-eleven\",\"password\":\"S3cure!pass\",\"email\":\"nicklen-eleven@example.com\",\"nickname\":\""
                        + "다".repeat(11) + "\"}");
        assertThat(tooLong.statusCode()).isEqualTo(400);
        assertThat(tooLong.body()).contains("닉네임은 2~10자여야 합니다.");
        assertThat(send(request("/api/v1/app")).body()).contains("\"maxNicknameLength\":10");

        // The 40-letter nickname made before stays while other things change.
        var member = userRepository.findByUsername("nicklen-forty").orElseThrow();
        var kept = sendJson("PUT", "/api/admin/members/" + member.getId(), "nicklen-admin", PASSWORD,
                "{\"nickname\":\"" + "나".repeat(40) + "\",\"email\":\"nicklen-forty2@example.com\"}");
        assertThat(kept.statusCode()).as(kept.body()).isEqualTo(200);
        assertThat(profiles.findById(member.getId()).orElseThrow().getEmail()).isEqualTo("nicklen-forty2@example.com");
    }

    @Test
    void theAdminMemberFormTakesTheLimit() throws Exception {
        setLimit(25);
        var page = send(request("/admin/members", "nicklen-admin", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(page.body()).contains("name=\"nickname\" required autocomplete=\"off\" maxlength=\"25\"");
    }

    private void setLimit(int max) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", String.valueOf(max),
                NicknameLengthLimit.KEY);
        settingCache.onSaved(new SiteSettingChangedEvent(NicknameLengthLimit.KEY));
    }
}
