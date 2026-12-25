package com.javaboard.security;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.config.SecurityConfig;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.AccountLockService;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.regex.Pattern;

import static com.javaboard.support.TestHtml.unversioned;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sign-in attempt limits and the security headers, in a context of its own whose limits (site settings
 * {@code login.*}) each test sets. Every request comes from 127.0.0.1, so the per-account limit is tested by setting
 * it no higher than the per-address ones.
 */
@TestPropertySource(properties = {
        "javaboard.security.login.default-max-failures-per-account-ip=3",
        // Above the most failures any other test here makes from 127.0.0.1 (the limiter is cleared after each test).
        "javaboard.security.login.default-max-failures-per-ip=6",
        "javaboard.security.login.default-max-failures-per-account=20"
})
class LoginThrottleTest extends WebIntegrationTest {

    private static final String PASSWORD = "S3cure!pass";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private SecurityAuditLogRepository auditRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptLimiter limiter;

    @Autowired
    private AccountLockService accountLockService;

    @AfterEach
    void reset() {
        limits(3, 6, 20);
        setting("login.lock_minutes", 15);
        limiter.clear();
        jdbcTemplate.update("DELETE FROM security_audit_logs");  // every row, failures included
    }

    @Test
    void repeatedFailuresFromOneAddressRefuseThatAccountFromThereForFormLoginAndBasicAuth() throws Exception {
        saveAdmin("throttle-admin");
        try (var browser = browser()) {
            for (int i = 0; i < 3; i++) {
                assertThat(adminLoginRedirect(browser, "throttle-admin", "Wrong!pass1")).isEqualTo("/admin/login?error=true");
            }
            // Even the right password is refused while locked, with its own message and the time left.
            assertThat(adminLoginRedirect(browser, "throttle-admin", PASSWORD)).isEqualTo("/admin/login?error=locked&minutes=15");
            assertThat(get(browser, "/admin/login?error=locked&minutes=15").body())
                    .contains("로그인 오류가 과도하게 발생하여 15분 동안 로그인이 차단되었습니다.")
                    .doesNotContain("아이디 또는 비밀번호가 올바르지 않습니다.");
            assertThat(get(browser, "/login?error=locked&minutes=%3Cb%3Ex%3C%2Fb%3E").body())
                    .contains("로그인 오류가 과도하게 발생하여 로그인이 잠시 차단되었습니다.").doesNotContain("<b>x</b>");

            // Only this address is refused: the account itself is not locked, so its owner signs in elsewhere.
            assertThat(userRepository.findByUsername("throttle-admin").orElseThrow().getLockedUntil()).isNull();

            var audit = auditRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
            assertThat(audit.getAction()).isEqualTo("LOGIN_FAILURE");
            assertThat(audit.getDetail()).isEqualTo("ACCOUNT_LOCKED");
        }
        assertThat(basic("throttle-admin", PASSWORD).statusCode()).isEqualTo(401);
    }

    @Test
    void failuresFromAllAddressesLockTheAccountInTheDatabase() throws Exception {
        limits(10, 10, 5);
        saveAdmin("throttle-account");
        try (var browser = browser()) {
            for (int i = 0; i < 5; i++) {
                assertThat(adminLoginRedirect(browser, "throttle-account", "Wrong!pass1")).isEqualTo("/admin/login?error=true");
            }
            assertThat(adminLoginRedirect(browser, "throttle-account", PASSWORD)).isEqualTo("/admin/login?error=locked&minutes=15");
        }
        // Locked in the database, so the lock holds across restarts and servers; the count starts again.
        var user = userRepository.findByUsername("throttle-account").orElseThrow();
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLoginFailedSince()).isNull();
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        assertThat(accountLockService.isLocked("throttle-account", Instant.now())).isTrue();
        assertThat(basic("throttle-account", PASSWORD).statusCode()).isEqualTo(401);
    }

    @Test
    void accountFailuresOlderThanTheWindowStartAgain() throws Exception {
        limits(10, 10, 5);
        saveAdmin("throttle-window");
        try (var browser = browser()) {
            for (int i = 0; i < 4; i++) {
                adminLoginRedirect(browser, "throttle-window", "Wrong!pass1");
            }
            assertThat(userRepository.findByUsername("throttle-window").orElseThrow().getLoginFailedSince()).isNotNull();
            // Sixteen minutes later (moved back in the database rather than waited for; the window is 15 minutes).
            jdbcTemplate.update("update users set login_failed_since = ? where username = 'throttle-window'",
                    java.sql.Timestamp.from(Instant.now().minusSeconds(16 * 60)));
            assertThat(adminLoginRedirect(browser, "throttle-window", "Wrong!pass1")).isEqualTo("/admin/login?error=true");
            assertThat(adminLoginRedirect(browser, "throttle-window", PASSWORD)).isEqualTo("/admin/dashboard");
        }
    }

    @Test
    void superAdministratorsSetTheLimitsOnTheSettingsScreen() throws Exception {
        saveAdmin("throttle-settings", AdminRole.SUPER_ADMIN);
        var response = sendJson("PUT", "/api/admin/settings", "throttle-settings", PASSWORD,
                "{\"settingKey\":\"login.lock_minutes\",\"settingValue\":\"30\",\"valueType\":\"NUMBER\"}");
        assertThat(response.statusCode()).isEqualTo(200);
        var refused = sendJson("PUT", "/api/admin/settings", "throttle-settings", PASSWORD,
                "{\"settingKey\":\"login.max_failures_per_account_ip\",\"settingValue\":\"1\",\"valueType\":\"NUMBER\"}");
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("IP·아이디별 실패 횟수 값은 2~1000 사이의 정수여야 합니다.");

        saveAdmin("throttle-thirty");
        try (var browser = browser()) {
            for (int i = 0; i < 3; i++) {
                adminLoginRedirect(browser, "throttle-thirty", "Wrong!pass1");
            }
            assertThat(adminLoginRedirect(browser, "throttle-thirty", PASSWORD)).isEqualTo("/admin/login?error=locked&minutes=30");
        }
    }

    @Test
    void theRightPasswordOnTheOtherKindsPageCountsAsAFailure() throws Exception {
        saveAdmin("kind-admin", AdminRole.SUPER_ADMIN);
        try (var browser = browser()) {
            // The super administrator's right password on the members' page is refused like a wrong one and counted, so
            // neither the warnings nor the lock reveal that it was right.
            assertThat(loginRedirect(browser, "kind-admin", PASSWORD)).isEqualTo("/login?error=true&left=2&minutes=15");
            assertThat(loginRedirect(browser, "kind-admin", PASSWORD)).isEqualTo("/login?error=true&left=1&minutes=15");
            assertThat(loginRedirect(browser, "kind-admin", PASSWORD)).isEqualTo("/login?error=locked&minutes=15");
            assertThat(adminLoginRedirect(browser, "kind-admin", PASSWORD)).isEqualTo("/admin/login?error=locked&minutes=15");
        }
    }

    /** The same for a name nobody has: the page tells no one which usernames exist. */
    @ParameterizedTest
    @ValueSource(strings = {"throttle-warned", "throttle-nobody"})
    void membersAreWarnedOfTheLastTriesAndToldOfTheLockAsItComes(String username) throws Exception {
        limits(4, 10, 20);
        if (username.equals("throttle-warned")) {
            members().member(username, PASSWORD, "예고회원");
        }
        try (var browser = browser()) {
            assertThat(loginRedirect(browser, username, "Wrong!pass1")).isEqualTo("/login?error=true");
            assertThat(get(browser, "/login?error=true").body()).contains("아이디 또는 비밀번호가 올바르지 않습니다.")
                    .doesNotContain("더 틀리면");
            assertThat(loginRedirect(browser, username, "Wrong!pass1")).isEqualTo("/login?error=true&left=2&minutes=15");
            var last = loginRedirect(browser, username, "Wrong!pass1");
            assertThat(last).isEqualTo("/login?error=true&left=1&minutes=15");
            assertThat(get(browser, last).body()).contains(
                    "아이디 또는 비밀번호가 올바르지 않습니다. 1번 더 틀리면 15분 동안 로그인할 수 없습니다.");
            assertThat(loginRedirect(browser, username, "Wrong!pass1")).as("the failure that locks says so itself")
                    .isEqualTo("/login?error=locked&minutes=15");
            assertThat(get(browser, "/login?error=true&left=%3Cb%3E1&minutes=15").body()).doesNotContain("더 틀리면", "<b>1");
        }
    }

    @Test
    void manyFailuresFromOneAddressRefuseEveryAccountFromIt() throws Exception {
        saveAdmin("ip-target");
        try (var browser = browser()) {
            // One failure per username, so no account reaches its own limit; the address does.
            for (int i = 0; i < 6; i++) {
                assertThat(adminLoginRedirect(browser, "ip-guess-" + i, "Wrong!pass1")).isEqualTo("/admin/login?error=true");
            }
            assertThat(adminLoginRedirect(browser, "ip-target", PASSWORD)).isEqualTo("/admin/login?error=locked&minutes=15");
        }
        assertThat(basic("ip-target", PASSWORD).statusCode()).isEqualTo(401);
        // The account itself is not locked: the refusal came from the address.
        assertThat(userRepository.findByUsername("ip-target").orElseThrow().getLockedUntil()).isNull();

        limiter.clear();
        try (var browser = browser()) {
            assertThat(adminLoginRedirect(browser, "ip-target", PASSWORD)).isEqualTo("/admin/dashboard");
        }
    }

    @Test
    void accountsWithoutALockAreNotLocked() {
        // locked_until is null for an account that was never locked, and there is no row for an unknown name.
        saveAdmin("throttle-never-locked");
        assertThat(accountLockService.isLocked("throttle-never-locked", Instant.now())).isFalse();
        assertThat(accountLockService.isLocked("throttle-no-such-user", Instant.now())).isFalse();

        jdbcTemplate.update("update users set locked_until = ? where username = 'throttle-never-locked'",
                java.sql.Timestamp.from(Instant.now().minusSeconds(60)));
        assertThat(accountLockService.isLocked("throttle-never-locked", Instant.now())).isFalse();
    }

    @Test
    void afterTheLockEndsTheRightPasswordSignsInAndClearsTheLock() throws Exception {
        limits(10, 10, 5);
        saveAdmin("throttle-expired");
        try (var browser = browser()) {
            for (int i = 0; i < 5; i++) {
                adminLoginRedirect(browser, "throttle-expired", "Wrong!pass1");
            }
            assertThat(adminLoginRedirect(browser, "throttle-expired", PASSWORD)).startsWith("/admin/login?error=locked");

            // Fifteen minutes later (moved back in the database rather than waited for).
            jdbcTemplate.update("update users set locked_until = ? where username = 'throttle-expired'",
                    java.sql.Timestamp.from(Instant.now().minusSeconds(1)));
            assertThat(adminLoginRedirect(browser, "throttle-expired", PASSWORD)).isEqualTo("/admin/dashboard");
        }
        var user = userRepository.findByUsername("throttle-expired").orElseThrow();
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLoginFailedSince()).isNull();
    }

    @Test
    void aSuccessfulSignInClearsTheFailureCount() throws Exception {
        saveAdmin("throttle-recover");
        try (var browser = browser()) {
            adminLoginRedirect(browser, "throttle-recover", "Wrong!pass1");
            adminLoginRedirect(browser, "throttle-recover", "Wrong!pass1");
            assertThat(jdbcTemplate.queryForObject(
                    "select failed_login_count from users where username = 'throttle-recover'", Integer.class)).isEqualTo(2);
            assertThat(adminLoginRedirect(browser, "throttle-recover", PASSWORD)).isEqualTo("/admin/dashboard");
            assertThat(jdbcTemplate.queryForObject(
                    "select failed_login_count from users where username = 'throttle-recover'", Integer.class)).isZero();
        }
    }

    @Test
    void aLockedAccountDoesNotBlockOtherAccounts() throws Exception {
        saveAdmin("throttle-target");
        saveAdmin("throttle-other");
        try (var browser = browser()) {
            for (int i = 0; i < 3; i++) {
                adminLoginRedirect(browser, "throttle-target", "Wrong!pass1");
            }
            assertThat(adminLoginRedirect(browser, "throttle-other", PASSWORD)).isEqualTo("/admin/dashboard");
        }
    }

    @Test
    void pagesAllowOnlyTheirOwnScriptsAndStyles() throws Exception {
        saveAdmin("headers-admin");
        try (var browser = browser()) {
            var login = get(browser, "/login");
            assertThat(login.headers().firstValue("Content-Security-Policy")).hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
            assertThat(unversioned(login.body())).contains("<link rel=\"stylesheet\" href=\"/site-ui/site.css\">").doesNotContain("<style");
            var css = get(browser, "/site-ui/site.css");
            assertThat(css.statusCode()).isEqualTo(200);
            assertThat(css.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValueSatisfying(type -> assertThat(type).startsWith("text/css"));

            assertThat(adminLoginRedirect(browser, "headers-admin", PASSWORD)).isEqualTo("/admin/dashboard");
            var dashboard = get(browser, "/admin/dashboard");
            assertThat(dashboard.statusCode()).isEqualTo(200);
            assertThat(dashboard.headers().firstValue("Content-Security-Policy")).hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
            assertThat(unversioned(dashboard.body())).contains("href=\"/admin/common-ui/admin.css\"")
                    .doesNotContain("cdn.tailwindcss.com").doesNotContain("<style");
            var adminCss = get(browser, "/admin/common-ui/admin.css");
            assertThat(adminCss.statusCode()).isEqualTo(200);
            assertThat(adminCss.body()).containsPattern("#admin-notice\\[hidden\\][^{]*\\{display:none!important\\}")
                    .containsPattern("\\.admin-read-only \\[data-manage\\][^{]*\\{display:none!important\\}");
        }
    }

    @Test
    void staticFilesAreCachedUnderContentHashedNamesAndCompressed() throws Exception {
        saveAdmin("cache-admin");
        try (var browser = browser()) {
            var login = get(browser, "/login");
            assertThat(login.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValueSatisfying(value -> assertThat(value).contains("no-store"));
            var loginCss = Pattern.compile("href=\"(/site-ui/site-[0-9a-f]{32}\\.css)\"").matcher(login.body());
            assertThat(loginCss.find()).isTrue();
            assertLongCached(get(browser, loginCss.group(1)), "public");

            assertThat(adminLoginRedirect(browser, "cache-admin", PASSWORD)).isEqualTo("/admin/dashboard");
            var dashboard = get(browser, "/admin/dashboard");
            assertThat(dashboard.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValueSatisfying(value -> assertThat(value).contains("no-store"));
            var adminCss = Pattern.compile("href=\"(/admin/common-ui/admin-[0-9a-f]{32}\\.css)\"").matcher(dashboard.body());
            assertThat(adminCss.find()).isTrue();
            var css = browser.send(htmlRequest(adminCss.group(1)).header(HttpHeaders.ACCEPT_ENCODING, "gzip").GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertLongCached(css, "private");
            assertThat(css.headers().firstValue(HttpHeaders.CONTENT_ENCODING)).hasValue("gzip");
        }
    }

    @Test
    void anySignedInUserLoadsAdminAssetsWithoutTheAdministratorCheck() throws Exception {
        userRepository.save(new User("asset-member", passwordEncoder.encode(PASSWORD)));
        try (var browser = browser()) {
            loginMember(browser, "asset-member", PASSWORD);
            assertThat(location(get(browser, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
            assertThat(get(browser, "/admin/common-ui/notice.js").statusCode()).isEqualTo(200);
        }
        // Signed out, assets are not served: refused files answer "not found" like any address without a page.
        assertThat(get(browser(), "/admin/common-ui/notice.js").statusCode()).isEqualTo(404);
    }

    /** A password on the request (HTTP Basic) for a signed-in page: no page takes it, so this is always 401. */
    private HttpResponse<String> basic(String username, String password) throws Exception {
        return HttpClient.newHttpClient().send(request("/my/points")
                .header(HttpHeaders.AUTHORIZATION, "Basic " + Base64.getEncoder()
                        .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8)))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Site files may be kept by a CDN too (public), the admin files by the browser only (private). */
    private static void assertLongCached(HttpResponse<?> response, String who) {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValueSatisfying(value ->
                assertThat(value).contains("max-age=31536000", who).doesNotContain("no-store"));
    }

    /** Sets the failure limits (site settings; the window and lock stay 15 minutes). */
    private void limits(int perAccountAndIp, int perIp, int perAccount) {
        setting("login.max_failures_per_account_ip", perAccountAndIp);
        setting("login.max_failures_per_ip", perIp);
        setting("login.max_failures_per_account", perAccount);
    }

    private void setting(String key, int value) {
        jdbcTemplate.update("update site_settings set setting_value = ? where setting_key = ?", String.valueOf(value), key);
    }

    private void saveAdmin(String username) {
        saveAdmin(username, AdminRole.ADMIN);
    }

    private void saveAdmin(String username, AdminRole role) {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))), role)));
    }

}
