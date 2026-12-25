package com.javaboard.security;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Sessions end once the account's password changes, for administrators and members alike. */
class SessionAccountGuardTest extends WebIntegrationTest {

    private static final String PASSWORD = "test-password";
    private static final String NEW_PASSWORD = "N3w!password";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void changingAnAdminPasswordEndsThatAdminsSessionsButNotTheEditors() throws Exception {
        saveAdmin("guard-super", "SUPER_ADMIN");
        var target = saveAdmin("guard-admin", "ADMIN");
        try (var editor = browser(); var victim = browser()) {
            login(editor, "guard-super", PASSWORD);
            login(victim, "guard-admin", PASSWORD);
            assertThat(get(victim, "/admin/dashboard").statusCode()).isEqualTo(200);

            var response = putPassword(editor, target.getId());
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);

            var page = get(victim, "/admin/dashboard");
            assertThat(page.statusCode()).isEqualTo(302);
            assertThat(URI.create(page.headers().firstValue(HttpHeaders.LOCATION).orElseThrow()).getPath()).isEqualTo("/admin/login");
            assertThat(getJson(victim, "/api/admin/settings").statusCode()).isEqualTo(401);
            assertThat(get(editor, "/admin/dashboard").statusCode()).isEqualTo(200);

            // The new password works; the old one does not.
            try (var fresh = browser()) {
                login(fresh, "guard-admin", NEW_PASSWORD);
                assertThat(get(fresh, "/admin/dashboard").statusCode()).isEqualTo(200);
            }
        }
    }

    @Test
    void changingYourOwnPasswordKeepsThisSessionAndEndsTheOthers() throws Exception {
        var self = saveAdmin("guard-self", "SUPER_ADMIN");
        try (var current = browser(); var other = browser()) {
            login(current, "guard-self", PASSWORD);
            login(other, "guard-self", PASSWORD);

            var response = putPassword(current, self.getId());
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);

            assertThat(get(current, "/admin/dashboard").statusCode()).isEqualTo(200);
            assertThat(get(other, "/admin/dashboard").statusCode()).isEqualTo(302);
        }
    }

    @Test
    void changingAMemberPasswordEndsTheMembersSession() throws Exception {
        var member = userRepository.save(new User("guard-member", passwordEncoder.encode(PASSWORD)));
        try (var browser = browser()) {
            loginMember(browser, "guard-member", PASSWORD);
            // Signed in but not an administrator.
            assertThat(location(get(browser, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);

            jdbcTemplate.update("update users set password_hash = ? where id = ?", passwordEncoder.encode(NEW_PASSWORD), member.getId());

            var page = get(browser, "/my/profile");
            assertThat(page.statusCode()).isEqualTo(302);
            assertThat(URI.create(page.headers().firstValue(HttpHeaders.LOCATION).orElseThrow()).getPath()).startsWith("/login");
        }
    }

    @Test
    void blockingOrWithdrawingAMemberEndsTheMembersSession() throws Exception {
        for (var status : List.of("BLOCKED", "WITHDRAWN")) {
            var member = userRepository.save(new User("guard-" + status.toLowerCase(), passwordEncoder.encode(PASSWORD)));
            try (var browser = browser()) {
                loginMember(browser, member.getUsername(), PASSWORD);
                assertThat(location(get(browser, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);

                jdbcTemplate.update("update users set status = ? where id = ?", status, member.getId());

                var page = get(browser, "/my/profile");
                assertThat(page.statusCode()).as(status).isEqualTo(302);
                assertThat(URI.create(page.headers().firstValue(HttpHeaders.LOCATION).orElseThrow()).getPath())
                        .startsWith("/login");
            }
        }
    }

    @Test
    void sessionsStaySignedInWhileThePasswordIsUnchanged() throws Exception {
        saveAdmin("guard-steady", "ADMIN");
        try (var browser = browser()) {
            login(browser, "guard-steady", PASSWORD);
            for (int i = 0; i < 3; i++) {
                assertThat(get(browser, "/admin/dashboard").statusCode()).isEqualTo(200);
                assertThat(getJson(browser, "/api/admin/settings").statusCode()).isEqualTo(200);
            }
        }
    }

    @Test
    void signedInSessionsAreKeptInTheDatabaseWithoutThePasswordHashUntilSignOut() throws Exception {
        saveAdmin("guard-stored", "ADMIN");
        try (var browser = browser()) {
            login(browser, "guard-stored", PASSWORD);
            assertThat(get(browser, "/admin/dashboard").statusCode()).isEqualTo(200);

            var hash = userRepository.findByUsername("guard-stored").orElseThrow().getPasswordHash();
            List<byte[]> attributes = jdbcTemplate.query("select a.attribute_bytes from spring_session_attributes a "
                            + "join spring_session s on s.primary_id = a.session_primary_id where s.principal_name = ?",
                    (row, index) -> row.getBytes(1), "guard-stored");
            assertThat(attributes).isNotEmpty();
            assertThat(attributes).allSatisfy(bytes ->
                    assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).doesNotContain(hash));

            // Signing out removes the stored session.
            var logout = browser.send(htmlRequest("/logout").header("X-XSRF-TOKEN", xsrfToken(browser))
                    .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(logout.statusCode()).isEqualTo(302);
            assertThat(jdbcTemplate.queryForObject("select count(*) from spring_session where principal_name = ?",
                    Integer.class, "guard-stored")).isZero();
        }
    }

    private AdminUser saveAdmin(String username, String role) {
        return grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User(username, passwordEncoder.encode(PASSWORD))), AdminRole.valueOf(role))));
    }

    private HttpResponse<String> putPassword(HttpClient client, Long adminUserId) throws Exception {
        // Loading the page sets the XSRF-TOKEN cookie for the session.
        assertThat(get(client, "/admin/users").statusCode()).isEqualTo(200);
        return client.send(request("/api/admin/users/" + adminUserId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header("X-XSRF-TOKEN", xsrfToken(client))
                .PUT(HttpRequest.BodyPublishers.ofString("""
                        {"nickname":"%1$s 닉네임","email":"%1$s@example.com","password":"%2$s"}
                        """.formatted("guard-" + adminUserId, NEW_PASSWORD)))
                .build(), HttpResponse.BodyHandlers.ofString());
    }
}
