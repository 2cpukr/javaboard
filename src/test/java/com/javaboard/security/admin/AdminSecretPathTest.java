package com.javaboard.security.admin;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.errorlog.NotFoundCounter;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The admin area behind a secret path ({@code JAVABOARD_ADMIN_PATH}) and an allowed address list that holds the test
 * client (HTTP Basic is never accepted there): the plain addresses answer 404, the secret ones work with the
 * sign-in form and session, and every admin link and redirect carries the secret path.
 */
@TestPropertySource(properties = {
        "javaboard.security.admin.path=test-secret-door",
        "javaboard.not-found.scheduled-flush=false",
        "javaboard.security.admin.allowed-ips=127.0.0.1, 10.0.0.0/8",
})
class AdminSecretPathTest extends WebIntegrationTest {

    private static final String DOOR = "/test-secret-door";
    private static final String USERNAME = "secret-path-admin";
    private static final String PASSWORD = "S3cure!pass";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private NotFoundCounter notFound;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void admin() {
        if (userRepository.findByUsername(USERNAME).isEmpty()) {
            grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                    userRepository.save(new User(USERNAME, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        }
    }

    @Test
    void plainAdminAddressesAnswerNotFound() throws Exception {
        try (var browser = browser()) {
            for (var path : new String[]{"/admin", "/admin/login", "/admin/dashboard", "/admin/common-ui/admin.css",
                    "/api/admin/settings", "/%61dmin/login", "/board/../admin/login", DOOR + "/elsewhere"}) {
                assertThat(get(browser, path).statusCode()).as(path).isEqualTo(404);
            }
            assertThat(get(browser, "/").statusCode()).isEqualTo(200);
        }
        // Counted as the admin area's 404s, never with the secret path.
        notFound.flush();
        assertThat(jdbcTemplate.queryForList("SELECT last_path FROM not_found_logs WHERE admin_area AND status = 404", String.class))
                .contains("/elsewhere").noneMatch(path -> path.contains("test-secret-door"));
    }

    @Test
    void signInAndPagesWorkUnderTheSecretPath() throws Exception {
        try (var browser = browser()) {
            var page = get(browser, DOOR + "/admin/login");
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.body()).contains("action=\"" + DOOR + "/admin/login\"").contains(DOOR + "/admin/common-ui/admin")
                    .doesNotContain("\"/admin/");

            var fields = new LinkedHashMap<String, String>();
            fields.put("username", USERNAME);
            fields.put("password", PASSWORD);
            assertThat(location(submitForm(browser, DOOR + "/admin/login", DOOR + "/admin/login", fields)))
                    .isEqualTo(DOOR + "/admin/dashboard");

            var dashboard = get(browser, DOOR + "/admin/dashboard");
            assertThat(dashboard.statusCode()).isEqualTo(200);
            assertThat(dashboard.body()).contains("href=\"" + DOOR + "/admin/settings\"").doesNotContain("href=\"/admin/");
            // The admin scripts call ../api/admin/..., which resolves under the secret path.
            assertThat(getJson(browser, DOOR + "/api/admin/settings").statusCode()).isEqualTo(200);
            assertThat(getJson(browser, "/api/admin/settings").statusCode()).isEqualTo(404);
            // The site header's link to the admin portal carries the secret path too.
            assertThat(get(browser, "/").body()).contains(DOOR + "/admin/dashboard");
        }
    }

    @Test
    void signedOutVisitorsAreSentToTheSecretSignInPage() throws Exception {
        try (var browser = browser()) {
            assertThat(location(get(browser, DOOR + "/admin/dashboard"))).isEqualTo(DOOR + "/admin/login");

            // Back to the screen that was asked for, at the secret address.
            var next = DOOR + "/admin/login?next=/admin/members";
            assertThat(location(get(browser, DOOR + "/admin/members"))).isEqualTo(next);
            assertThat(location(submitForm(browser, next, DOOR + "/admin/login",
                    java.util.Map.of("username", USERNAME, "password", PASSWORD)))).isEqualTo(DOOR + "/admin/members");
        }
    }

    @Test
    void theSecretAdminAddressOpensTheSignInPageThenTheDashboard() throws Exception {
        try (var browser = browser()) {
            for (var path : new String[]{DOOR + "/admin", DOOR + "/admin/"}) {
                assertThat(location(get(browser, path))).as(path).isEqualTo(DOOR + "/admin/login");
            }
            var fields = new LinkedHashMap<String, String>();
            fields.put("username", USERNAME);
            fields.put("password", PASSWORD);
            submitForm(browser, DOOR + "/admin/login", DOOR + "/admin/login", fields);
            assertThat(location(get(browser, DOOR + "/admin"))).isEqualTo(DOOR + "/admin/dashboard");
        }
    }

    @Test
    void httpBasicIsRefusedWithoutAChallenge() throws Exception {
        var basic = java.util.Base64.getEncoder().encodeToString((USERNAME + ":" + PASSWORD).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        HttpResponse<String> response = HttpClient.newHttpClient().send(request(DOOR + "/api/admin/settings")
                .header(HttpHeaders.AUTHORIZATION, "Basic " + basic).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue(HttpHeaders.WWW_AUTHENTICATE)).isEmpty();
    }
}
