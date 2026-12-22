package com.javaboard.security.admin;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** A module door behind the secret admin path: {@code /<secret>/member-admin} only. Usernames start with "door-secret-". */
@Import(AdminEntranceWebTest.Door.class)
@TestPropertySource(properties = "javaboard.security.admin.path=door-secret-path")
class AdminEntranceSecretPathTest extends WebIntegrationTest {

    private static final String SECRET = "/door-secret-path";

    @Test
    void theDoorOpensOnlyUnderTheSecretPath() throws Exception {
        try (var client = browser()) {
            assertThat(get(client, "/member-admin/login").statusCode()).isEqualTo(404);
            assertThat(get(client, "/member-admin").statusCode()).isEqualTo(404);
            var signIn = get(client, SECRET + "/member-admin/login");
            assertThat(signIn.statusCode()).isEqualTo(200);
            assertThat(signIn.body()).contains("action=\"" + SECRET + "/member-admin/login\"");
        }
        members().admin("door-secret-super", "Admin!pass12", AdminRole.SUPER_ADMIN);
        try (var client = browser()) {
            assertThat(submitLogin(client, SECRET + "/member-admin/login", "door-secret-super", "Admin!pass12")
                    .statusCode()).isEqualTo(302);
            var moved = get(client, SECRET + "/admin/member-groups");
            assertThat(moved.statusCode()).isEqualTo(302);
            assertThat(location(moved)).endsWith(SECRET + "/member-admin/member-groups");
            assertThat(get(client, SECRET + "/member-admin/member-groups").body()).contains(
                    "href=\"" + SECRET + "/member-admin/member-audit-logs\"", "href=\"" + SECRET + "/admin/dashboard\"");
        }
    }
}
