package com.javaboard.security.admin;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A module door to the admin area ({@link AdminEntrance}): here {@code /member-admin} owning the menus whose keys start
 * with {@code member-} (회원그룹 관리, 회원 감사 로그). Usernames start with "door-".
 */
@Import(AdminEntranceWebTest.Door.class)
class AdminEntranceWebTest extends WebIntegrationTest {

    private static final String PASSWORD = "Admin!pass12";

    @TestConfiguration
    static class Door {
        @Bean
        AdminEntrance memberDoor() {
            return new AdminEntrance() {
                public String path() {
                    return "member-admin";
                }

                public String menuPrefix() {
                    return "member-";
                }

                public String label() {
                    return "회원 관리";
                }
            };
        }
    }

    @Test
    void theDoorShowsOnlyItsOwnMenusAndTheirPagesOpenOnlyThere() throws Exception {
        members().admin("door-super", PASSWORD, AdminRole.SUPER_ADMIN);
        var page = page("/member-admin/member-groups", "door-super");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("회원 관리", "href=\"/member-admin/member-groups\"",
                        "href=\"/member-admin/member-audit-logs\"", "door-switch", "href=\"/admin/dashboard\"")
                .doesNotContain("href=\"/admin/settings\"", "href=\"/member-admin/settings\"",
                        "href=\"/admin/member-groups\"");

        var site = page("/admin/dashboard", "door-super");
        assertThat(site.statusCode()).isEqualTo(200);
        assertThat(site.body()).contains("href=\"/admin/settings\"", "href=\"/member-admin/\"")
                .doesNotContain("href=\"/admin/member-groups\"", "href=\"/member-admin/member-groups\"");

        var moved = page("/admin/member-groups?page=2", "door-super");
        assertThat(moved.statusCode()).isEqualTo(302);
        assertThat(location(moved)).endsWith("/member-admin/member-groups?page=2");
        assertThat(page("/member-admin/settings", "door-super").statusCode()).isEqualTo(404);

        var home = page("/member-admin/dashboard", "door-super");
        assertThat(home.statusCode()).isEqualTo(302);
        assertThat(location(home)).endsWith("/member-admin/member-groups");
    }

    @Test
    void theDoorHasItsOwnSignInPageAndAManagerOfItsMenusIsSentThere() throws Exception {
        var keeper = members().admin("door-keeper", PASSWORD, AdminRole.ADMIN);
        for (var permission : new AclPermission[]{AclPermission.READ, AclPermission.MANAGE}) {
            aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "member-groups", permission,
                    AclSubjectType.ADMIN, String.valueOf(keeper.getId())));
        }
        try (var client = browser()) {
            var refused = location(get(client, "/member-admin/member-groups?page=2"));
            assertThat(refused).isEqualTo("/member-admin/login?next=/admin/member-groups?page=2");
            var signIn = get(client, "/member-admin/login?next=/admin/member-groups");
            assertThat(signIn.statusCode()).isEqualTo(200);
            assertThat(signIn.body()).contains("회원 관리자 로그인", "action=\"/member-admin/login\"");
            var answer = submitLogin(client, "/member-admin/login", "door-keeper", PASSWORD);
            assertThat(answer.statusCode()).isEqualTo(302);
            assertThat(location(answer)).endsWith("/member-admin/member-groups");
        }
        var site = page("/admin/dashboard", "door-keeper");
        assertThat(site.statusCode()).isEqualTo(302);
        assertThat(location(site)).endsWith("/member-admin/");
        assertThat(page("/member-admin/member-groups", "door-keeper").body()).doesNotContain("door-switch");
        assertThat(page("/member-admin/member-audit-logs", "door-keeper").statusCode()).isEqualTo(403);
    }

    private HttpResponse<String> page(String path, String admin) throws Exception {
        return send(request(path, admin, PASSWORD).setHeader(HttpHeaders.ACCEPT, "text/html"));
    }
}
