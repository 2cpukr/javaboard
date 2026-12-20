package com.javaboard.controller.admin;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The admin "회원 레벨" page and the level tools of member management: names and icons, the highest level (lowered
 * only once nothing uses the levels above), one member's level and the bulk change. Usernames start with "lvadm-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberLevelAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Level!pass1";
    private static final String ADMIN = "lvadm-admin";
    private static final String LEVELS = "/api/admin/member-levels";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private long member;
    private long adminUser;

    @BeforeAll
    void seed() {
        var admin = userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(admin, AdminRole.ADMIN)));
        adminUser = admin.getId();
        member = userRepository.save(new User("lvadm-member", passwordEncoder.encode(PASSWORD))).getId();
    }

    @AfterEach
    void tenLevels() throws Exception {
        jdbcTemplate.update("UPDATE users SET member_level = 2 WHERE username LIKE 'lvadm-%'");
        jdbcTemplate.update("DELETE FROM acl_policies WHERE subject_type = 'LEVEL' AND resource_type = 'TEST_LEVEL'");
        call("PUT", LEVELS + "/highest", "{\"highest\":10}");
    }

    private java.net.http.HttpResponse<String> call(String method, String path, String body) throws Exception {
        return sendJson(method, path, ADMIN, PASSWORD, body);
    }

    @Test
    void levelsStartAtTenAndTakeANameAndAnIcon() throws Exception {
        var list = call("GET", LEVELS, "");
        assertThat(JsonPath.<List<String>>read(list.body(), "$[*].name")).hasSize(10).startsWith("비회원", "레벨 2")
                .endsWith("레벨 10");

        assertThat(uploadFile(LEVELS + "/icons", ADMIN, PASSWORD, "x.svg", "image/svg+xml",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8)).statusCode()).isEqualTo(400);
        var uploaded = uploadFile(LEVELS + "/icons", ADMIN, PASSWORD, "icon.png", "image/png", PNG);
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(201);
        String icon = JsonPath.read(uploaded.body(), "$.iconFile");

        var saved = call("PUT", LEVELS + "/3", "{\"name\":\" 새싹 \",\"iconFile\":\"" + icon + "\"}");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(saved.body(), "$.name")).isEqualTo("새싹");
        assertThat(JsonPath.<String>read(saved.body(), "$.iconUrl")).isEqualTo("/level-icons/" + icon);
        assertThat(lastAudit("LEVEL_UPDATE")).containsEntry("target_id", "3").containsEntry("detail", "username=lvadm-admin, changed=name,icon");
        var served = send(request("/level-icons/" + icon));
        assertThat(served.statusCode()).isEqualTo(200);
        assertThat(served.headers().firstValue("Content-Type")).hasValue("image/png");

        assertThat(call("PUT", LEVELS + "/3", "{\"name\":\"레벨 3\",\"iconFile\":null}").statusCode()).isEqualTo(200);
        assertThat(send(request("/level-icons/" + icon)).statusCode()).as("the replaced icon is removed").isEqualTo(404);
        assertThat(call("PUT", LEVELS + "/3", "{\"name\":\" \"}").statusCode()).isEqualTo(400);
    }

    @Test
    void theHighestLevelIsLoweredOnlyOnceNothingUsesTheLevelsAbove() throws Exception {
        var changed = call("PATCH", "/api/admin/members/" + member + "/level", "{\"level\":9}");
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(changed.body(), "$.level")).isEqualTo(9);
        assertThat(lastAudit("MEMBER_LEVEL_UPDATE")).containsEntry("detail", "username=lvadm-admin, from=2,to=9");
        aclPolicyRepository.save(AclPolicy.allow("TEST_LEVEL", "x", AclPermission.READ, AclSubjectType.LEVEL, "10"));

        var refused = call("PUT", LEVELS + "/highest", "{\"highest\":8}");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("레벨 9 이상 회원 1명", "레벨 9 이상 권한 규칙 1개");

        jdbcTemplate.update("DELETE FROM acl_policies WHERE resource_type = 'TEST_LEVEL'");
        var bulk = call("POST", "/api/admin/members/levels", "{\"from\":9,\"to\":3}");
        assertThat(bulk.statusCode()).as(bulk.body()).isEqualTo(200);
        assertThat(JsonPath.<Integer>read(bulk.body(), "$.changed")).isEqualTo(1);
        assertThat(lastAudit("MEMBER_LEVEL_BULK_UPDATE")).containsEntry("detail", "username=lvadm-admin, from=9,to=3,count=1");

        var lowered = call("PUT", LEVELS + "/highest", "{\"highest\":8}");
        assertThat(lowered.statusCode()).as(lowered.body()).isEqualTo(200);
        assertThat(JsonPath.<List<Integer>>read(lowered.body(), "$[*].level")).hasSize(8);
        assertThat(lastAudit("LEVEL_HIGHEST_UPDATE")).containsEntry("detail", "username=lvadm-admin, from=10,to=8");
        assertThat(call("PATCH", "/api/admin/members/" + member + "/level", "{\"level\":9}").statusCode()).isEqualTo(400);
        assertThat(call("PUT", LEVELS + "/highest", "{\"highest\":1}").statusCode()).isEqualTo(400);

        assertThat(send(request("/admin/members?level=3", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body()).contains("data-id=\"" + member + "\"");
        assertThat(send(request("/admin/members?level=4", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body()).doesNotContain("data-id=\"" + member + "\"");
    }

    @Test
    void administratorAccountsKeepTheHighestLevel() throws Exception {
        assertThat(call("PATCH", "/api/admin/members/" + adminUser + "/level", "{\"level\":3}").statusCode()).isEqualTo(404);
        jdbcTemplate.update("UPDATE users SET member_level = 9 WHERE username LIKE 'lvadm-%'");
        call("POST", "/api/admin/members/levels", "{\"from\":9,\"to\":4}");
        assertThat(jdbcTemplate.queryForObject("SELECT member_level FROM users WHERE id = ?", Integer.class, adminUser))
                .isEqualTo(9);
        assertThat(jdbcTemplate.queryForObject("SELECT member_level FROM users WHERE id = ?", Integer.class, member))
                .isEqualTo(4);
    }
}
