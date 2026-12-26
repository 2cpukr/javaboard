package com.javaboard.controller.admin.account;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.admin.AdminUserService;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A member made an administrator (지정) and dismissed again (해제), and the account kinds: the super administrator is an
 * administrator only, while registered and appointed administrators are members too and sign in to each side apart.
 * Usernames start with "appoint-" (contexts are shared).
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminAppointTest extends WebIntegrationTest {

    private static final String API = "/api/admin/users";
    private static final String PASSWORD = "Appoint!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminUserService service;

    @BeforeAll
    void seedAccounts() {
        String hash = passwordEncoder.encode(PASSWORD);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User("appoint-super", hash)), AdminRole.SUPER_ADMIN)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User("appoint-admin", hash)), AdminRole.ADMIN)));
        for (var name : new String[]{"appoint-member", "appoint-again", "appoint-twice"}) {
            userRepository.save(new User(name, hash));
        }
        for (var name : new String[]{"appoint-admin", "appoint-member", "appoint-again", "appoint-twice"}) {
            members().nickname(name, nickname(name));
        }
    }

    @Test
    void aSuperAdministratorAppointsAMemberWhoStaysAMemberAndDismissesThemAgain() throws Exception {
        var response = appoint("appoint-super", "appoint-member", true);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        assertThat(json.read("$.kind", String.class)).isEqualTo("APPOINTED");
        assertThat(json.read("$.role", String.class)).isEqualTo("ADMIN");
        assertThat(json.read("$.otpExempt", Boolean.class)).isTrue();
        Long adminId = json.read("$.id", Long.class);
        assertThat(lastAudit("ADMIN_USER_APPOINT")).containsEntry("TARGET_ID", String.valueOf(adminId));
        assertThat(service.findAll()).anyMatch(view -> view.username().equals("appoint-member") && view.kind().equals("APPOINTED"));

        // The same id signs in to the site as a member and to /admin as an administrator, each on its own form.
        loginMember(browser(), "appoint-member", PASSWORD);
        var admin = browser();
        login(admin, "appoint-member", PASSWORD);
        assertThat(get(admin, "/admin/dashboard").statusCode()).isEqualTo(200);
        // While an administrator, the member screens cannot block the account.
        var userId = userRepository.findByUsername("appoint-member").orElseThrow().getId();
        assertThat(blockMember(userId).statusCode()).isEqualTo(404);

        var dismissed = dismiss(adminId);
        assertThat(dismissed.statusCode()).as(dismissed.body()).isEqualTo(204);
        assertThat(lastAudit("ADMIN_USER_DISMISS")).containsEntry("TARGET_ID", String.valueOf(adminId));
        var account = adminUserRepository.findById(adminId).orElseThrow();
        assertThat(account.getIsActive()).isFalse();
        assertThat(account.isOtpExempt()).isFalse();
        assertThat(userRepository.findById(userId).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(service.findAll()).noneMatch(view -> view.username().equals("appoint-member"));
        // Back to a plain member: the site still signs in, /admin no longer does, and member screens manage it again.
        loginMember(browser(), "appoint-member", PASSWORD);
        assertThat(adminLoginRedirect(browser(), "appoint-member", PASSWORD)).startsWith(ADMIN_LOGIN + "?");
        assertThat(blockMember(userId).statusCode()).isEqualTo(200);
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", userId);
    }

    @Test
    void aDismissedMemberCanBeAppointedAgainButNotTwice() throws Exception {
        var first = JsonPath.parse(appoint("appoint-super", "appoint-again", false).body()).read("$.id", Long.class);
        assertThat(dismiss(first).statusCode()).isEqualTo(204);
        var again = appoint("appoint-super", "appoint-again", false);
        assertThat(again.statusCode()).isEqualTo(201);
        assertThat(JsonPath.parse(again.body()).read("$.id", Long.class)).isEqualTo(first);

        assertThat(appoint("appoint-super", "appoint-twice", false).statusCode()).isEqualTo(201);
        assertProblem(appoint("appoint-super", "appoint-twice", false), 409, API + "/appoint", "이미 관리자인 계정입니다.");
        assertProblem(appoint("appoint-super", "appoint-admin", false), 409, API + "/appoint", "이미 관리자인 계정입니다.");
        // The form asks the same rule before it is sent.
        assertThat(checked("appoint-super", nickname("appoint-twice"))).contains("이미 관리자인 계정입니다.");
        assertThat(checked("appoint-super", "appoint-twice")).contains("회원을 찾을 수 없습니다.");
        // By the whole nickname only: a username names nobody.
        assertThat(send(appointing("appoint-super", "appoint-twice", false)).statusCode()).isEqualTo(404);
        assertProblem(appoint("appoint-super", "appoint-nobody", false), 404, API + "/appoint", "회원을 찾을 수 없습니다.");
    }

    @Test
    void onlyASuperAdministratorAppoints() throws Exception {
        assertThat(appoint("appoint-admin", "appoint-member", false).statusCode()).isEqualTo(403);
        assertThat(checked("appoint-super", nickname("appoint-member"))).isEqualTo("{\"refused\":null}");
        assertThat(send(checking("appoint-admin", nickname("appoint-member"))).statusCode()).isEqualTo(403);
    }

    @Test
    void aRegisteredAdministratorIsAMemberTooButTheSuperAdministratorIsNot() throws Exception {
        loginMember(browser(), "appoint-admin", PASSWORD);
        assertThat(loginRedirect(browser(), "appoint-super", PASSWORD)).startsWith(MEMBER_LOGIN + "?");
        assertThat(appSignIn("appoint-admin", PASSWORD).statusCode()).isEqualTo(200);
        assertThat(appSignIn("appoint-super", PASSWORD).statusCode()).isNotEqualTo(200);
    }

    @Test
    void aSuperAdministratorCannotBeExemptFromOtp() throws Exception {
        var superId = adminUserRepository.findByUser_Id(userRepository.findByUsername("appoint-super").orElseThrow().getId())
                .orElseThrow().getId();
        var request = request(API + "/" + superId, "appoint-super", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString("{\"email\":null,\"password\":null,\"otpExempt\":true}"));
        assertThat(send(withCsrf(request, "appoint-super", PASSWORD)).statusCode()).isEqualTo(400);
    }

    private static String nickname(String username) {
        return username + " 님";
    }

    private HttpResponse<String> appoint(String by, String username, boolean otpExempt) throws Exception {
        return send(appointing(by, nickname(username), otpExempt));
    }

    private HttpRequest.Builder appointing(String by, String nickname, boolean otpExempt) throws Exception {
        var request = request(API + "/appoint", by, PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"nickname\":\"%s\",\"otpExempt\":%s}".formatted(nickname, otpExempt)));
        return withCsrf(request, by, PASSWORD);
    }

    private String checked(String by, String nickname) throws Exception {
        return send(checking(by, nickname)).body();
    }

    private HttpRequest.Builder checking(String by, String nickname) throws Exception {
        return request(API + "/appoint/check?nickname=" + java.net.URLEncoder.encode(nickname, java.nio.charset.StandardCharsets.UTF_8), by, PASSWORD);
    }

    private HttpResponse<String> dismiss(Long adminId) throws Exception {
        return send(withCsrf(request(API + "/" + adminId, "appoint-super", PASSWORD).DELETE(), "appoint-super", PASSWORD));
    }

    private HttpResponse<String> blockMember(Long userId) throws Exception {
        var request = request("/api/admin/members/" + userId + "/status", "appoint-super", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"status\":\"BLOCKED\",\"reason\":\"광고\",\"noEnd\":true}"));
        return send(withCsrf(request, "appoint-super", PASSWORD));
    }
}
