package com.javaboard.security;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "로그인 유지" ({@link KeepSignedIn}): the members' login page offers it while the site setting is on, a login with
 * it keeps its session for the set days with a cookie that outlives the browser, a login without it is the usual
 * session, and the administrators' login neither shows nor honours it. Usernames start with "keep-".
 */
class KeepSignedInTest extends WebIntegrationTest {

    private static final String PASSWORD = "Keep!pass1";
    private static final String BOX = "name=\"keep\"";

    @Autowired
    private UserRepository users;

    @Autowired
    private AdminUserRepository adminUsers;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void defaults() {
        set(KeepSignedIn.ENABLED_KEY, "true");
        set(KeepSignedIn.DAYS_KEY, "30");
    }

    private void set(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    private void member(String username) {
        users.save(new User(username, passwordEncoder.encode(PASSWORD)));
    }

    private HttpResponse<String> signIn(String page, String username, boolean keep) throws Exception {
        var fields = keep
                ? Map.of("username", username, "password", PASSWORD, KeepSignedIn.PARAMETER, "true")
                : Map.of("username", username, "password", PASSWORD);
        return submitForm(browser(), page, page, fields);
    }

    private static String sessionCookie(HttpResponse<String> answer) {
        return answer.headers().allValues("Set-Cookie").stream()
                .filter(cookie -> cookie.startsWith("SESSION=")).reduce((first, last) -> last).orElseThrow();
    }

    private int idleSeconds(String username) {
        return jdbcTemplate.queryForObject(
                "SELECT MAX(MAX_INACTIVE_INTERVAL) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Integer.class, username);
    }

    @Test
    void aLoginWithTheBoxTickedIsKeptForTheSetDaysAndOneWithoutIsTheUsualSession() throws Exception {
        member("keep-ticked");
        member("keep-plain");
        assertThat(get(browser(), MEMBER_LOGIN).body()).contains(BOX, "로그인 유지");
        set(KeepSignedIn.DAYS_KEY, "7");

        var kept = signIn(MEMBER_LOGIN, "keep-ticked", true);
        assertThat(location(kept)).isEqualTo("/");
        assertThat(sessionCookie(kept)).as("a cookie that outlives the browser").containsIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-ticked")).isEqualTo((int) Duration.ofDays(7).toSeconds());

        var plain = signIn(MEMBER_LOGIN, "keep-plain", false);
        assertThat(location(plain)).isEqualTo("/");
        assertThat(sessionCookie(plain)).as("gone when the browser closes").doesNotContainIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-plain")).isLessThanOrEqualTo((int) Duration.ofHours(1).toSeconds());
    }

    @Test
    void whileTheSettingIsOffThePageHasNoBoxAndTheParameterIsIgnored() throws Exception {
        member("keep-off");
        set(KeepSignedIn.ENABLED_KEY, "false");

        assertThat(get(browser(), MEMBER_LOGIN).body()).doesNotContain(BOX, "로그인 유지");
        var answer = signIn(MEMBER_LOGIN, "keep-off", true);
        assertThat(location(answer)).isEqualTo("/");
        assertThat(sessionCookie(answer)).doesNotContainIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-off")).isLessThanOrEqualTo((int) Duration.ofHours(1).toSeconds());
    }

    @Test
    void theAdministratorsLoginNeitherShowsNorHonoursIt() throws Exception {
        adminUsers.save(new AdminUser(users.save(new User("keep-admin", passwordEncoder.encode(PASSWORD))),
                AdminRole.SUPER_ADMIN));

        assertThat(get(browser(), ADMIN_LOGIN).body()).doesNotContain(BOX, "로그인 유지");
        var answer = signIn(ADMIN_LOGIN, "keep-admin", true);
        assertThat(location(answer)).startsWith("/admin");
        assertThat(sessionCookie(answer)).doesNotContainIgnoringCase("Max-Age=");
        assertThat(idleSeconds("keep-admin")).isLessThanOrEqualTo((int) Duration.ofHours(1).toSeconds());
    }
}
