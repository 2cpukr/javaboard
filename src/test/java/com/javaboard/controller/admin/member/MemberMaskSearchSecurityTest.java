package com.javaboard.controller.admin.member;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: the member list masks usernames and emails, nicknames and emails; 개인정보 보기 shows them, audited and
 * limited. Searching by a part of them would tell them letter by letter, unseen, so no administrator can.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberMaskSearchSecurityTest extends WebIntegrationTest {

    private static final String READER = "masksearch-reader";
    private static final String MANAGER = "masksearch-manager";
    private static final String PASSWORD = "MaskSearch!pass1";

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private PasswordEncoder encoder;

    private String row;

    @BeforeAll
    void seed() throws Exception {
        allow(admin(READER), AclPermission.READ);
        var manager = admin(MANAGER);
        allow(manager, AclPermission.READ);
        allow(manager, AclPermission.MANAGE);
        var created = sendJson("POST", "/api/admin/members", MANAGER, PASSWORD, """
                {"username":"zqhidden-name","password":"Mem!pass12","email":"zqsecret.mail@example.com","nickname":"가려진닉"}""");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        row = "data-id=\"" + JsonPath.parse(created.body()).read("$.id", Long.class) + "\"";
    }

    @Test
    void nobodyGuessesAMaskedValueByItsParts() throws Exception {
        for (var part : new String[]{"zqhid", "hidden-name", "zqsec", "secret.mail", "mail@example.com", "@example.com", "가려진", "%", "zqhidden-nam_"}) {
            assertThat(list(READER, part)).as(part).doesNotContain(row);
            assertThat(list(MANAGER, part)).as("who may open the member's information: " + part).doesNotContain(row);
        }
    }

    @Test
    void aMemberIsFoundByTheWholeNicknameUsernameOrEmail() throws Exception {
        for (var known : new String[]{"가려진닉", "ZQhidden-name", "zqsecret.mail@example.com"}) {
            assertThat(list(READER, known)).as(known).contains(row);
            assertThat(list(MANAGER, known)).as(known).contains(row);
        }
    }

    private String list(String username, String text) throws Exception {
        var response = send(request("/admin/members?q=" + URLEncoder.encode(text, StandardCharsets.UTF_8), username, PASSWORD)
                .header("Accept", "text/html"));
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private AdminUser admin(String username) {
        return admins.save(new AdminUser(users.save(new User(username, encoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    private void allow(AdminUser admin, AclPermission permission) {
        aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "members", permission, AclSubjectType.ADMIN,
                String.valueOf(admin.getId())));
    }
}
