package com.javaboard.controller.admin.member;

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
    // The list shows members masked, so a result is told by its row (the member's id).
    private String alpha;
    private String beta;
    private String gamma;

    @BeforeAll
    void seed() throws Exception {
        grantAllAdminMenus(admins.save(new AdminUser(users.save(new User(ADMIN, encoder.encode(PASSWORD))), AdminRole.ADMIN)));
        alpha = row(create("srch-alpha", "검색알파", "alpha-mail@example.com"));
        beta = row(create("srch-beta", "검색베타", "beta-mail@example.com"));
        long blocked = create("srch-gamma", "검색감마_100%", "gamma-mail@example.com");
        gamma = row(blocked);
        assertThat(sendJson("PATCH", "/api/admin/members/" + blocked + "/status", ADMIN, PASSWORD,
                "{\"status\":\"BLOCKED\",\"reason\":\"광고\",\"noEnd\":true}").statusCode()).isEqualTo(200);
    }

    @Test
    void findsAWholeNicknameUsernameOrEmailInAnyCase() throws Exception {
        assertThat(list("q=" + encode("검색알파"))).contains(alpha).doesNotContain(beta);
        assertThat(list("q=SRCH-BETA")).contains(beta).doesNotContain(alpha);
        assertThat(list("q=gamma-MAIL@example.com")).contains(gamma).doesNotContain(beta);
        // Wildcards are plain letters.
        assertThat(list("q=" + encode("검색감마_100%"))).contains(gamma).doesNotContain(alpha);
        assertThat(list("q=" + encode("검색감마%"))).doesNotContain(gamma);
    }

    @Test
    void filtersByStatusAndKeepsTheSearchInThePageLinks() throws Exception {
        assertThat(list("status=BLOCKED")).contains(gamma).doesNotContain(alpha);
        assertThat(list("q=srch-gamma&status=BLOCKED")).contains(gamma);
        assertThat(list("q=srch-gamma&status=ACTIVE")).doesNotContain(gamma);
        // Withdrawn members have their own menu; an unknown status is ignored.
        assertThat(list("q=srch-gamma&status=WITHDRAWN")).contains(gamma);
        assertThat(list("q=srch-gamma&status=nope")).contains(gamma);
        assertThat(list("q=" + encode("없는회원zz"))).contains("조건에 맞는 회원이 없습니다.");
        var page = list("q=srch-gamma&status=BLOCKED");
        assertThat(page).contains("name=\"q\"").contains("value=\"srch-gamma\"").contains("<option value=\"BLOCKED\" selected=\"selected\">");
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

    private static String row(long id) {
        return "<tr class=\"member-row align-middle hover:bg-slate-50/60\" data-id=\"" + id + "\">";
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
