package com.javaboard.controller.admin;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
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

/** The admin member list's search box and status filter. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberSearchTest extends WebIntegrationTest {

    private static final String ADMIN = "member-search-admin";
    private static final String PASSWORD = "Se4rch!pass";

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private PasswordEncoder encoder;

    @BeforeAll
    void seed() throws Exception {
        grantAllAdminMenus(admins.save(new AdminUser(users.save(new User(ADMIN, encoder.encode(PASSWORD))), AdminRole.ADMIN)));
        create("srch-alpha", "검색알파", "alpha-mail@example.com");
        create("srch-beta", "검색베타", "beta-mail@example.com");
        long blocked = create("srch-gamma", "검색감마_100%", "gamma-mail@example.com");
        assertThat(sendJson("PATCH", "/api/admin/members/" + blocked + "/status", ADMIN, PASSWORD,
                "{\"status\":\"BLOCKED\"}").statusCode()).isEqualTo(200);
    }

    @Test
    void searchesNicknamesUsernamesAndEmailsInAnyCase() throws Exception {
        assertThat(list("q=" + encode("알파"))).contains("srch-alpha").doesNotContain("srch-beta");
        assertThat(list("q=SRCH-BETA")).contains("srch-beta").doesNotContain("srch-alpha");
        assertThat(list("q=gamma-MAIL")).contains("srch-gamma").doesNotContain("srch-beta");
        // Wildcards are plain letters.
        assertThat(list("q=" + encode("_100%"))).contains("srch-gamma").doesNotContain("srch-alpha");
        assertThat(list("q=" + encode("%"))).contains("srch-gamma").doesNotContain("srch-beta");
    }

    @Test
    void filtersByStatusAndKeepsTheSearchInThePageLinks() throws Exception {
        assertThat(list("q=srch-&status=BLOCKED")).contains("srch-gamma").doesNotContain("srch-alpha");
        assertThat(list("q=srch-&status=ACTIVE")).contains("srch-alpha", "srch-beta").doesNotContain("srch-gamma");
        // Withdrawn members have their own menu; an unknown status is ignored.
        assertThat(list("q=srch-&status=WITHDRAWN")).contains("srch-alpha", "srch-gamma");
        assertThat(list("q=srch-&status=nope")).contains("srch-alpha", "srch-gamma");
        assertThat(list("q=" + encode("없는회원zz"))).contains("조건에 맞는 회원이 없습니다.");
        var page = list("q=srch-&status=BLOCKED");
        assertThat(page).contains("name=\"q\"").contains("value=\"srch-\"").contains("<option value=\"BLOCKED\" selected=\"selected\">");
    }

    private String list(String query) throws Exception {
        var response = send(request("/admin/members?" + query, ADMIN, PASSWORD).header("Accept", "text/html"));
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private long create(String username, String nickname, String email) throws Exception {
        var created = sendJson("POST", "/api/admin/members", ADMIN, PASSWORD, """
                {"username":"%s","password":"Mem!pass12","email":"%s","nickname":"%s"}""".formatted(username, email, nickname));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return JsonPath.parse(created.body()).read("$.id", Long.class);
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
