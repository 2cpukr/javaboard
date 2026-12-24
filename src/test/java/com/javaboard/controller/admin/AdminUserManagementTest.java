package com.javaboard.controller.admin;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.DatabaseUserDetailsService;
import com.javaboard.service.admin.AdminUserService;
import com.javaboard.service.member.AccountService;
import com.javaboard.service.member.MemberAccountRules;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static com.javaboard.support.TestHtml.unversioned;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminUserManagementTest extends WebIntegrationTest {

    private static final String API = "/api/admin/users";
    private static final String PAGE = "/admin/users";
    private static final String PASSWORD = "test-password";
    private static final String PROTECTED_MESSAGE = "보호된 관리자 계정(슈퍼 관리자)은 삭제할 수 없습니다.";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserProfileRepository profileRepository;

    @Autowired
    private AdminAuditLogRepository auditRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminUserService service;

    @Autowired
    private DatabaseUserDetailsService userDetailsService;

    private AdminUser superAdmin;
    private AdminUser otherSuperAdmin;

    @BeforeAll
    void seedAccounts() {
        String hash = passwordEncoder.encode(PASSWORD);
        superAdmin = saveAdmin("users-super", hash, "SUPER_ADMIN");
        otherSuperAdmin = saveAdmin("users-super-2", hash, "SUPER_ADMIN");
        saveAdmin("users-admin", hash, "ADMIN");
        userRepository.save(new User("users-member", hash));
    }

    private AdminUser saveAdmin(String username, String hash, String role) {
        return grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User(username, hash)), AdminRole.valueOf(role))));
    }

    @Test
    void superAdminCreatesAnAdminWithHashedPasswordProfileAndAudit() throws Exception {
        var response = post("users-super", """
                {"username":"  New-Admin01 ","password":"S3cure!pass","nickname":" 새관리자01 ","email":" New01@Example.com "}
                """, true);

        assertThat(response.statusCode()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        assertThat(json.read("$.username", String.class)).isEqualTo("new-admin01");
        assertThat(json.read("$.email", String.class)).isEqualTo("new01@example.com");
        assertThat(json.read("$.role", String.class)).isEqualTo("ADMIN");
        assertThat(json.read("$.active", Boolean.class)).isTrue();
        assertThat(json.read("$.protectedAccount", Boolean.class)).isFalse();
        assertThat(response.body()).doesNotContain("S3cure!pass", "password");

        var user = userRepository.findByUsername("new-admin01").orElseThrow();
        assertThat(user.getPasswordHash()).isNotEqualTo("S3cure!pass").startsWith("$2");
        assertThat(passwordEncoder.matches("S3cure!pass", user.getPasswordHash())).isTrue();
        assertThat(profileRepository.findById(user.getId())).hasValueSatisfying(profile -> {
            assertThat(profile.getEmail()).isEqualTo("new01@example.com");
            assertThat(profile.getNickname()).isEqualTo("새관리자01");
        });
        Long adminId = json.read("$.id", Long.class);
        var account = adminUserRepository.findById(adminId).orElseThrow();
        assertThat(account.getAdminRole()).isEqualTo(AdminRole.ADMIN);

        var audit = auditFor("ADMIN_USER_CREATE", adminId);
        assertThat(audit.getHttpMethod()).isEqualTo("POST");
        assertThat(audit.getPath()).isEqualTo(API);
        assertThat(audit.getTargetType()).isEqualTo("ADMIN_USER");
        assertThat(audit.getAdminUser().getId()).isEqualTo(superAdmin.getId());
        assertThat(audit.getDetail()).isEqualTo("username=users-super").doesNotContain("S3cure!pass");

        // The new account signs in with the password it was created with (403, not 401), but starts with no
        // admin menu permissions until a super administrator grants them.
        assertThat(send(request("/api/admin/settings", "new-admin01", "S3cure!pass")).statusCode()).isEqualTo(403);
        assertThat(send(request("/api/admin/settings", "new-admin01", "wrong-pass")).statusCode()).isEqualTo(401);
    }

    @Test
    void duplicateUsernameOrEmailIsRejectedWithConflict() throws Exception {
        assertThat(post("users-super", """
                {"username":"dup-admin","password":"S3cure!pass","nickname":"중복관리자1","email":"dup@example.com"}
                """, true).statusCode()).isEqualTo(201);

        assertProblem(post("users-super", """
                {"username":"DUP-ADMIN","password":"S3cure!pass","nickname":"중복관리자2","email":"other@example.com"}
                """, true), 409, API, "이미 사용 중인 아이디입니다.");
        assertProblem(post("users-super", """
                {"username":"dup-admin2","password":"S3cure!pass","nickname":"중복관리자3","email":"DUP@example.com"}
                """, true), 409, API, "이미 사용 중인 이메일입니다.");
        assertThat(userRepository.findByUsername("dup-admin2")).isEmpty();
    }

    @Test
    void invalidInputReturnsFieldErrors() throws Exception {
        var problem = assertProblemAt(post("users-super", """
                {"username":"ab","password":"short","nickname":"a","email":"not-an-email"}
                """, true), 400, API);
        assertThat(problem.read("$.errors", java.util.Map.class)).containsKeys("username", "password", "nickname", "email");
        assertThat(problem.jsonString()).doesNotContain("short");
        assertThat(userRepository.findByUsername("ab")).isEmpty();

        // Long enough but without a digit or symbol: refused on create and on a password change alike.
        var weakCreate = assertProblemAt(post("users-super", """
                {"username":"weak-admin","password":"password1","nickname":"약한관리자","email":"weak-admin@example.com"}
                """, true), 400, API);
        assertThat(weakCreate.read("$.errors", java.util.Map.class)).containsOnlyKeys("password");
        var target = createAdmin("weak-change");
        var weakChange = assertProblemAt(put("users-super", target, """
                {"nickname":"weak-change 닉네임","email":"weak-change@example.com","password":"12345678"}
                """, true), 400, API + "/" + target);
        assertThat(weakChange.read("$.errors", java.util.Map.class)).containsOnlyKeys("password");
        assertThat(send(request("/api/admin/settings", "weak-change", "S3cure!pass")).statusCode()).isEqualTo(200);
    }

    @Test
    void regularAdminCanViewButCannotCreateOrDelete() throws Exception {
        assertProblem(post("users-admin", """
                {"username":"by-admin","password":"S3cure!pass","nickname":"관리자가만듦","email":"by-admin@example.com"}
                """, true), 403, API, "요청에 대한 접근이 거부되었습니다.");
        assertThat(userRepository.findByUsername("by-admin")).isEmpty();

        var target = createAdmin("target-of-admin");
        assertThat(delete("users-admin", target, true).statusCode()).isEqualTo(403);
        assertThat(adminUserRepository.findById(target).orElseThrow().getIsActive()).isTrue();

        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "users-admin");
            var page = client.send(htmlRequest(PAGE).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.body()).contains("관리자 추가·수정·삭제는 슈퍼 관리자만 할 수 있습니다.");
            assertThat(page.body()).containsPattern("현재 로그인 계정: <strong[^>]*>users-admin</strong>\\s*\\(<span[^>]*>ADMIN</span>\\)");
            assertThat(page.body()).contains("title=\"슈퍼 관리자만 삭제할 수 있습니다.\"");
            assertThat(page.body()).containsPattern("id=\"open-create\"[^>]*disabled=\"disabled\"");
        }
    }

    @Test
    void memberAndAnonymousCannotUseTheApi() throws Exception {
        var body = """
                {"username":"by-member","password":"S3cure!pass","nickname":"회원이만듦","email":"by-member@example.com"}
                """;
        assertThat(post("users-member", body, true).statusCode()).isEqualTo(403);
        assertThat(post(null, body, true).statusCode()).isEqualTo(401);
        assertThat(userRepository.findByUsername("by-member")).isEmpty();
    }

    @Test
    void requestsWithoutCsrfTokenAreRejected() throws Exception {
        assertProblem(post("users-super", """
                {"username":"no-csrf","password":"S3cure!pass","nickname":"토큰없음","email":"no-csrf@example.com"}
                """, false), 403, API, "요청에 대한 접근이 거부되었습니다.");
        var target = createAdmin("no-csrf-target");
        assertThat(delete("users-super", target, false).statusCode()).isEqualTo(403);
        assertThat(adminUserRepository.findById(target).orElseThrow().getIsActive()).isTrue();
    }

    @Test
    void superAdminAccountsCannotBeDeleted() throws Exception {
        assertProblem(delete("users-super", otherSuperAdmin.getId(), true), 403,
                API + "/" + otherSuperAdmin.getId(), PROTECTED_MESSAGE);
        assertProblem(delete("users-super", superAdmin.getId(), true), 403,
                API + "/" + superAdmin.getId(), PROTECTED_MESSAGE);

        for (var id : List.of(superAdmin.getId(), otherSuperAdmin.getId())) {
            var account = adminUserRepository.findById(id).orElseThrow();
            assertThat(account.getIsActive()).isTrue();
            assertThat(userRepository.findById(account.getUser().getId()).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);
            assertThat(auditRepository.findAll()).noneMatch(log -> "ADMIN_USER_DELETE".equals(log.getAction())
                    && String.valueOf(id).equals(log.getTargetId()));
        }
    }

    @Test
    void serviceRefusesToDeleteSuperAdminEvenWhenCalledDirectly() {
        var principal = userDetailsService.loadUserByUsername("users-super");
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try {
            assertThatThrownBy(() -> service.delete(otherSuperAdmin.getId()))
                    .isInstanceOfSatisfying(BusinessException.class, exception -> {
                        assertThat(exception.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                        assertThat(exception.getMessage()).isEqualTo(PROTECTED_MESSAGE);
                    });
        } finally {
            SecurityContextHolder.clearContext();
        }
        assertThat(adminUserRepository.findById(otherSuperAdmin.getId()).orElseThrow().getIsActive()).isTrue();
    }

    @Test
    void deleteIsASoftDeleteThatHidesTheAccountAndBlocksItsAccess() throws Exception {
        var target = createAdmin("to-delete");
        assertThat(send(request("/api/admin/settings", "to-delete", "S3cure!pass")).statusCode()).isEqualTo(200);

        var response = delete("users-super", target, true);
        assertThat(response.statusCode()).isEqualTo(204);

        var account = adminUserRepository.findById(target).orElseThrow();
        assertThat(account.getIsActive()).isFalse();
        var user = userRepository.findById(account.getUser().getId()).orElseThrow();
        assertThat(user.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(user.getWithdrawnAt()).isNotNull();

        var audit = auditFor("ADMIN_USER_DELETE", target);
        assertThat(audit.getHttpMethod()).isEqualTo("DELETE");
        assertThat(audit.getAdminUser().getId()).isEqualTo(superAdmin.getId());

        assertThat(service.findAll()).noneMatch(view -> view.username().equals("to-delete"));
        assertThat(send(request("/api/admin/settings", "to-delete", "S3cure!pass")).statusCode()).isEqualTo(401);
        // Deleting again, or reusing the username, is refused.
        assertThat(delete("users-super", target, true).statusCode()).isEqualTo(404);
        assertProblem(post("users-super", """
                {"username":"to-delete","password":"S3cure!pass","nickname":"다시쓰기","email":"reuse@example.com"}
                """, true), 409, API, "이미 사용 중인 아이디입니다.");
    }

    @Test
    void superAdminUpdatesEmailAndPasswordButNotTheUsername() throws Exception {
        var target = createAdmin("to-update");
        var response = put("users-super", target, """
                {"username":"renamed","nickname":"새이름관리자","email":" Updated@Example.com ","password":"N3w!password"}
                """, true);

        assertThat(response.statusCode()).isEqualTo(200);
        var json = JsonPath.parse(response.body());
        assertThat(json.read("$.username", String.class)).isEqualTo("to-update");
        assertThat(json.read("$.email", String.class)).isEqualTo("updated@example.com");
        assertThat(response.body()).doesNotContain("N3w!password");

        var account = adminUserRepository.findById(target).orElseThrow();
        var user = userRepository.findById(account.getUser().getId()).orElseThrow();
        assertThat(user.getUsername()).isEqualTo("to-update");
        assertThat(userRepository.findByUsername("renamed")).isEmpty();
        assertThat(passwordEncoder.matches("N3w!password", user.getPasswordHash())).isTrue();
        assertThat(profileRepository.findById(user.getId()).orElseThrow().getEmail()).isEqualTo("updated@example.com");

        assertThat(send(request("/api/admin/settings", "to-update", "N3w!password")).statusCode()).isEqualTo(200);
        assertThat(send(request("/api/admin/settings", "to-update", "S3cure!pass")).statusCode()).isEqualTo(401);

        var audit = auditFor("ADMIN_USER_UPDATE", target);
        assertThat(audit.getHttpMethod()).isEqualTo("PUT");
        assertThat(audit.getPath()).isEqualTo(API + "/{id}");
        assertThat(audit.getAdminUser().getId()).isEqualTo(superAdmin.getId());
        assertThat(audit.getDetail()).doesNotContain("N3w!password", "updated@example.com");
    }

    @Test
    void blankPasswordKeepsTheCurrentPassword() throws Exception {
        var target = createAdmin("keep-password");
        assertThat(put("users-super", target, """
                {"nickname":"keep-password 닉네임","email":"keep-password-2@example.com","password":""}
                """, true).statusCode()).isEqualTo(200);
        assertThat(put("users-super", target, """
                {"nickname":"keep-password 닉네임","email":"keep-password-3@example.com"}
                """, true).statusCode()).isEqualTo(200);
        assertThat(send(request("/api/admin/settings", "keep-password", "S3cure!pass")).statusCode()).isEqualTo(200);
    }

    @Test
    void updateValidatesInputAndRejectsDuplicateEmail() throws Exception {
        var target = createAdmin("update-checks");
        createAdmin("email-owner");
        var problem = assertProblemAt(put("users-super", target, """
                {"email":"bad","password":"short"}
                """, true), 400, API + "/" + target);
        assertThat(problem.read("$.errors", java.util.Map.class)).containsKeys("nickname", "email", "password");
        assertProblem(put("users-super", target, """
                {"nickname":"update-checks 닉네임","email":"Email-Owner@example.com"}
                """, true), 409, API + "/" + target, "이미 사용 중인 이메일입니다.");
        // Saving the account's own current email is not a conflict.
        assertThat(put("users-super", target, """
                {"nickname":"update-checks 닉네임","email":"update-checks@example.com"}
                """, true).statusCode()).isEqualTo(200);
    }

    @Test
    void onlyTheOwnerCanEditAProtectedSuperAdminAccount() throws Exception {
        assertProblem(put("users-super", otherSuperAdmin.getId(), """
                {"nickname":"가로채기","email":"takeover@example.com","password":"Takeover!1"}
                """, true), 403, API + "/" + otherSuperAdmin.getId(), "보호된 관리자 계정(슈퍼 관리자)은 본인만 수정할 수 있습니다.");
        var other = userRepository.findById(otherSuperAdmin.getUser().getId()).orElseThrow();
        assertThat(passwordEncoder.matches(PASSWORD, other.getPasswordHash())).isTrue();
        assertThat(profileRepository.findById(other.getId())).isEmpty();

        // The super admin can set its own email; a profile is created when it has none.
        var self = put("users-super", superAdmin.getId(), """
                {"nickname":"사이트지기","email":"users-super@example.com"}
                """, true);
        assertThat(self.statusCode()).isEqualTo(200);
        assertThat(profileRepository.findById(superAdmin.getUser().getId()).orElseThrow().getEmail())
                .isEqualTo("users-super@example.com");
        assertThat(profileRepository.findById(superAdmin.getUser().getId()).orElseThrow().getNickname()).isEqualTo("사이트지기");
    }

    @Test
    void anAdministratorsNicknameIsNeverTheUsername() throws Exception {
        // Refused when it only reads the same, on adding and on changing; nothing is saved.
        var body = """
                {"username":"nick-admin","password":"S3cure!pass","nickname":"Nick-Admin","email":"nick-admin@example.com"}
                """;
        assertProblem(post("users-super", body, true), 400, API, MemberAccountRules.NICKNAME_IS_USERNAME);
        assertThat(userRepository.findByUsername("nick-admin")).isEmpty();

        // The words kept from members ("운영자") are an administrator's to use; a taken nickname is not.
        var created = post("users-super", body.replace("Nick-Admin", "운영자 하나"), true);
        assertThat(created.statusCode()).isEqualTo(201);
        var target = JsonPath.parse(created.body()).read("$.id", Long.class);
        assertThat(JsonPath.parse(created.body()).read("$.nickname", String.class)).isEqualTo("운영자 하나");
        assertProblem(post("users-super", body.replace("nick-admin", "nick-admin2").replace("Nick-Admin", "운영자하나"), true),
                409, API, AccountService.NICKNAME_TAKEN);
        assertProblem(put("users-super", target, """
                {"nickname":"NICK-ADMIN","email":"nick-admin@example.com"}
                """, true), 400, API + "/" + target, MemberAccountRules.NICKNAME_IS_USERNAME);
        assertThat(put("users-super", target, """
                {"nickname":"운영자 둘","email":"nick-admin@example.com"}
                """, true).statusCode()).isEqualTo(200);
        assertThat(service.findAll()).anyMatch(view -> view.username().equals("nick-admin")
                && "운영자 둘".equals(view.nickname()) && !view.nicknameNeeded());
    }

    @Test
    void theListTellsWhichAdministratorsStillNeedANickname() throws Exception {
        // One made without a profile, and one from before whose nickname is the username.
        saveAdmin("nameless-admin", passwordEncoder.encode(PASSWORD), "ADMIN");
        var target = createAdmin("idnick-admin");
        var profile = profileRepository.findById(adminUserRepository.findById(target).orElseThrow().getUser().getId()).orElseThrow();
        profile.setNickname("idnick-admin");
        profileRepository.save(profile);

        var html = page();
        assertThat(row(html, "nameless-admin")).contains("닉네임 없음</span>").doesNotContain("data-nickname");
        assertThat(row(html, "idnick-admin")).contains("아이디와 같음</span>").doesNotContain("data-nickname", "class=\"nickname ");
        // Saving anything else asks for a new nickname first.
        assertProblem(put("users-super", target, """
                {"nickname":"idnick-admin","email":"idnick-admin@example.com"}
                """, true), 400, API + "/" + target, MemberAccountRules.NICKNAME_IS_USERNAME);
    }

    @Test
    void updateRequiresSuperAdminCsrfAndALiveAccount() throws Exception {
        var target = createAdmin("update-guard");
        var body = """
                {"nickname":"update-guard 닉네임","email":"guard@example.com","password":"Guard!pass1"}
                """;
        assertThat(put("users-admin", target, body, true).statusCode()).isEqualTo(403);
        assertThat(put("users-super", target, body, false).statusCode()).isEqualTo(403);
        assertThat(send(request("/api/admin/settings", "update-guard", "S3cure!pass")).statusCode()).isEqualTo(200);

        assertThat(delete("users-super", target, true).statusCode()).isEqualTo(204);
        assertThat(put("users-super", target, body, true).statusCode()).isEqualTo(404);
    }

    @Test
    void superAdminChangesAnotherAdministratorsRoleAndActiveState() throws Exception {
        var target = createAdmin("standing-target");
        var account = adminUserRepository.findById(target).orElseThrow();
        account.setOtpExempt(true);
        adminUserRepository.save(account);

        assertThat(standing("users-super", target, "SUPER_ADMIN", true, true).statusCode()).isEqualTo(204);
        account = adminUserRepository.findById(target).orElseThrow();
        assertThat(account.getAdminRole()).isEqualTo(AdminRole.SUPER_ADMIN);
        assertThat(account.isOtpExempt()).as("a super administrator always uses a second step").isFalse();
        assertThat(auditFor("ADMIN_USER_STANDING", target).getDetail()).endsWith("role=SUPER_ADMIN, active=true");

        assertThat(standing("users-super", target, "ADMIN", false, true).statusCode()).isEqualTo(204);
        account = adminUserRepository.findById(target).orElseThrow();
        assertThat(account.getAdminRole()).isEqualTo(AdminRole.ADMIN);
        assertThat(account.getIsActive()).isFalse();
        assertThat(send(request("/api/admin/settings", "standing-target", "S3cure!pass")).statusCode())
                .as("an inactive administrator cannot use the admin area").isEqualTo(403);
        assertThat(service.findAll()).anyMatch(view -> view.username().equals("standing-target") && !view.active());
        assertThat(row(page(), "standing-target")).contains(">비활성</span>", "class=\"edit-standing ");

        assertThat(standing("users-super", target, "ADMIN", true, true).statusCode()).isEqualTo(204);
        assertThat(adminUserRepository.findById(target).orElseThrow().getIsActive()).isTrue();
        assertThat(service.findAll()).anyMatch(view -> view.username().equals("standing-target") && view.active());
    }

    @Test
    void standingIsRefusedForYourselfAppointeesOthersAndWithoutCsrf() throws Exception {
        assertProblem(standing("users-super", superAdmin.getId(), "ADMIN", true, true), 400,
                API + "/" + superAdmin.getId() + "/standing", "자기 계정의 역할·활성은 바꿀 수 없습니다.");
        assertThat(standing("users-admin", otherSuperAdmin.getId(), "ADMIN", true, true).statusCode()).isEqualTo(403);
        assertThat(standing("users-super", otherSuperAdmin.getId(), "ADMIN", true, false).statusCode()).isEqualTo(403);
        assertThat(standing("users-super", 999_999L, "ADMIN", true, true).statusCode()).isEqualTo(404);
        var missing = sendStanding("users-super", otherSuperAdmin.getId(), "{}", true);
        assertThat(missing.statusCode()).isEqualTo(400);
        assertThat(adminUserRepository.findById(otherSuperAdmin.getId()).orElseThrow().getAdminRole()).isEqualTo(AdminRole.SUPER_ADMIN);
        assertThat(row(page(), "users-super")).doesNotContain("edit-standing");
    }

    private String page() throws Exception {
        return send(request(PAGE, "users-super", PASSWORD).header("Accept", "text/html")).body();
    }

    private HttpResponse<String> standing(String username, Long id, String role, boolean active, boolean withCsrf) throws Exception {
        return sendStanding(username, id, "{\"role\":\"" + role + "\",\"active\":" + active + "}", withCsrf);
    }

    private HttpResponse<String> sendStanding(String username, Long id, String body, boolean withCsrf) throws Exception {
        var request = request(API + "/" + id + "/standing", username, PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString(body));
        if (withCsrf) {
            withCsrf(request, username, PASSWORD);
        }
        return send(request);
    }

    @Test
    void deletingAnUnknownAdminReturnsNotFound() throws Exception {
        assertProblem(delete("users-super", 999_999L, true), 404, API + "/999999", "관리자 계정을 찾을 수 없습니다.");
    }

    @Test
    void usersPageShowsTheListWithProtectedRowsAndSidebar() throws Exception {
        createAdmin("listed-admin");
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "users-super");
            var page = client.send(htmlRequest(PAGE).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(page.statusCode()).isEqualTo(200);
            String html = unversioned(page.body());
            assertThat(html).contains("<title>관리자 관리 | Javaboard</title>", "users-ui/users.js",
                    "신규 관리자 추가",
                    "id=\"create-dialog\"", "id=\"delete-dialog\"", "listed-admin@example.com");
            // Nickname, username and email, one to a line, like the member list.
            assertThat(html).satisfies(inOrder(">ID</th>", ">닉네임 · 아이디 · 이메일</th>", ">로그인 IP</th>", ">역할 · 상태 · 로그인 · 생성일</th>", ">관리</th>"));
            assertThat(html).doesNotContain("활성화 여부", "colspan=\"6\"");
            assertThat(row(html, "listed-admin")).satisfies(inOrder("<span class=\"nickname ", "listed-admin 닉네임</span>", "<span class=\"username ", "listed-admin</span>",
                    "<div class=\"email ", "listed-admin@example.com", "class=\"role-badge ", ">ADMIN</span>", "활성",
                    "<div class=\"created-at "));
            assertThat(row(html, "listed-admin")).containsPattern("<div class=\"created-at [^\"]*\"\\s+title=\"생성 \\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\">생성 \\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}</div>");
            assertThat(cookies.getCookieStore().getCookies()).anyMatch(cookie -> "XSRF-TOKEN".equals(cookie.getName()));
            assertThat(html).doesNotContainPattern("id=\"open-create\"[^>]*disabled=\"disabled\"");
            assertThat(html).doesNotContain("manage-note");

            // Sidebar: order, the renamed audit menu, and the active item.
            assertThat(html).satisfies(inOrder("href=\"/admin/dashboard\"", "href=\"/admin/settings\"",
                    "href=\"/admin/member-groups\"", "href=\"/admin/members\"", "href=\"/admin/users\"", "관리자 관리", "href=\"/admin/audit-logs\"", "관리자 감사 로그"));
            assertThat(html).containsPattern("<a href=\"/admin/users\"[^>]*class=\"[^\"]*\\bactive\\b[^>]*aria-current=\"page\"");

            String superRow = row(html, "users-super");
            assertThat(superRow).contains("보호됨");
            assertThat(superRow).containsPattern("class=\"delete-user[^>]*disabled=\"disabled\"");
            String normalRow = row(html, "listed-admin");
            assertThat(normalRow).doesNotContain("보호됨");
            assertThat(normalRow).doesNotContainPattern("class=\"delete-user[^>]*disabled=\"disabled\"");
            // A super admin may edit only its own protected account.
            assertThat(superRow).doesNotContainPattern("class=\"edit-user[^>]*disabled=\"disabled\"");
            assertThat(row(html, "users-super-2")).containsPattern("class=\"edit-user[^>]*disabled=\"disabled\"");
            assertThat(normalRow).doesNotContainPattern("class=\"edit-user[^>]*disabled=\"disabled\"");
            assertThat(normalRow).contains("data-email=\"listed-admin@example.com\"");
            assertThat(html).contains("id=\"edit-dialog\"", "name=\"passwordConfirm\"");

            var script = client.send(htmlRequest("/admin/users-ui/users.js").build(), HttpResponse.BodyHandlers.ofString());
            assertThat(script.statusCode()).isEqualTo(200);
            assertThat(script.body()).contains("adminApi.client", "../api/admin/users", "DELETE");

            var audit = client.send(htmlRequest("/admin/audit-logs").build(), HttpResponse.BodyHandlers.ofString());
            assertThat(audit.body()).contains("<title>관리자 감사 로그 | Javaboard</title>", ">관리자 감사 로그</h1>");
        }
    }

    @Test
    void usersPageRequiresAnActiveAdministrator() throws Exception {
        try (var client = browser()) {
            var anonymous = client.send(htmlRequest(PAGE).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(anonymous.statusCode()).isEqualTo(302);
            assertThat(anonymous.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                    assertThat(URI.create(value).getPath()).isEqualTo("/admin/login"));
        }
        assertThat(send(request(PAGE, "users-member", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)).statusCode()).isEqualTo(403);
    }

    private static String row(String html, String username) {
        var matcher = Pattern.compile("<tr class=\"admin-user-row (?:(?!</tr>).)*?<span class=\"username [^>]*>"
                + Pattern.quote(username) + "</span>.*?</tr>", Pattern.DOTALL).matcher(html);
        assertThat(matcher.find()).as("row for " + username).isTrue();
        return matcher.group();
    }

    private Long createAdmin(String username) throws Exception {
        var response = post("users-super", """
                {"username":"%1$s","password":"S3cure!pass","nickname":"%1$s 닉네임","email":"%1$s@example.com"}
                """.formatted(username), true);
        assertThat(response.statusCode()).isEqualTo(201);
        Long id = JsonPath.parse(response.body()).read("$.id", Long.class);
        grantAllAdminMenus(adminUserRepository.findById(id).orElseThrow());
        return id;
    }

    private AdminAuditLog auditFor(String action, Long adminId) {
        return auditRepository.findAll().stream()
                .filter(log -> action.equals(log.getAction()) && String.valueOf(adminId).equals(log.getTargetId()))
                .findFirst().orElseThrow();
    }

    private HttpResponse<String> post(String username, String body, boolean withCsrf) throws Exception {
        var request = request(API, username, PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (withCsrf) {
            withCsrf(request, username, PASSWORD);
        }
        return send(request);
    }

    private HttpResponse<String> put(String username, Long id, String body, boolean withCsrf) throws Exception {
        var request = request(API + "/" + id, username, PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString(body));
        if (withCsrf) {
            withCsrf(request, username, PASSWORD);
        }
        return send(request);
    }

    private HttpResponse<String> delete(String username, Long id, boolean withCsrf) throws Exception {
        var request = request(API + "/" + id, username, PASSWORD).DELETE();
        if (withCsrf) {
            withCsrf(request, username, PASSWORD);
        }
        return send(request);
    }

    private void login(HttpClient client, String username) throws Exception {
        login(client, username, PASSWORD);
    }

}
