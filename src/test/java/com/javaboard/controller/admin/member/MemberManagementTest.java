package com.javaboard.controller.admin.member;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.service.member.MemberPurgeService;
import com.javaboard.service.member.MemberRestoreService;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.member.MemberAutoPurge;
import com.javaboard.service.member.MemberMask;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.wordfilter.WordFilterList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static com.javaboard.support.TestHtml.unversioned;
import static org.assertj.core.api.Assertions.assertThat;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberManagementTest extends WebIntegrationTest {

    private static final String API = "/api/admin/members";
    private static final String PAGE = "/admin/members";
    private static final String GROUPS_API = "/api/admin/member-groups";
    private static final String WITHDRAWN_API = "/api/admin/withdrawn-members";
    private static final String WITHDRAWN_PAGE = "/admin/withdrawn-members";
    private static final String PASSWORD = "test-password";

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private UserProfileRepository profileRepository;

    @Autowired
    private MemberAutoPurge autoPurge;

    @Autowired
    private UserGroupRepository groupRepository;

    @Autowired
    private UserGroupMemberRepository membershipRepository;

    @Autowired
    private AdminAuditLogRepository auditRepository;

    @Autowired
    private com.javaboard.repository.member.UserOAuthAccountRepository oauthLinks;

    @Autowired
    private PasswordEncoder passwordEncoder;


    private AdminUser admin;

    @BeforeAll
    void seedAccounts() {
        String hash = passwordEncoder.encode(PASSWORD);
        admin = grantAllAdminMenus(adminUserRepository.save(new AdminUser(userRepository.save(new User("members-admin", hash)), AdminRole.ADMIN)));
        userRepository.save(new User("members-plain", hash));
        groupRepository.save(new UserGroup("COMPANY", "기업회원", null));
        groupRepository.save(new UserGroup("SELLER", "판매회원", null));
        groupRepository.save(new UserGroup("ADVERTISER", "광고회원", null));
        var retired = new UserGroup("RETIRED", "종료그룹", null);
        retired.setIsActive(false);
        groupRepository.save(retired);
    }

    @Test
    void newMemberWithoutSelectedGroupsHasNoGroup() throws Exception {
        var response = post("""
                {"username":" Member-Default ","password":"S3cure!pass","email":" Default@Example.com ","nickname":" 기본회원 "}
                """, true);

        assertThat(response.statusCode()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        // Answers show the member masked like the list; the values are stored whole.
        assertThat(json.read("$.username", String.class)).isEqualTo("me************");
        assertThat(json.read("$.nickname", String.class)).isEqualTo("기***");
        assertThat(json.read("$.email", String.class)).isEqualTo("de****@example.com");
        assertThat(json.read("$.status", String.class)).isEqualTo("ACTIVE");
        List<String> codes = json.read("$.groups[*].code");
        assertThat(codes).isEmpty();
        assertThat(response.body()).doesNotContain("S3cure!pass");

        Long id = json.read("$.id", Long.class);
        assertThat(groupCodesInDb(id)).isEmpty();
        var user = userRepository.findById(id).orElseThrow();
        assertThat(passwordEncoder.matches("S3cure!pass", user.getPasswordHash())).isTrue();
        assertThat(profileRepository.findById(id).orElseThrow().getEmail()).isEqualTo("default@example.com");
        assertThat(adminUserRepository.findByUser_Id(id)).isEmpty();

        var audit = auditFor("MEMBER_CREATE", id);
        assertThat(audit.getHttpMethod()).isEqualTo("POST");
        assertThat(audit.getPath()).isEqualTo(API);
        assertThat(audit.getTargetType()).isEqualTo("MEMBER");
        assertThat(audit.getAdminUser().getId()).isEqualTo(admin.getId());
        assertThat(audit.getDetail()).doesNotContain("S3cure!pass", "default@example.com");
    }

    @Test
    void memberCanHoldSeveralGroupsAndThePageShowsEachBadge() throws Exception {
        var response = post("""
                {"username":"multi-group","password":"S3cure!pass","email":"multi@example.com","nickname":"다중그룹",
                 "groupCodes":["SELLER","COMPANY"]}
                """, true);

        assertThat(response.statusCode()).isEqualTo(201);
        Long id = JsonPath.parse(response.body()).read("$.id", Long.class);
        List<String> codes = JsonPath.parse(response.body()).read("$.groups[*].code");
        assertThat(codes).containsExactly("COMPANY", "SELLER");
        assertThat(groupCodesInDb(id)).containsExactly("COMPANY", "SELLER");

        String row = row(page(), "multi-group");
        assertThat(row).satisfies(inOrder("data-code=\"COMPANY\"", "기업회원", "data-code=\"SELLER\"", "판매회원"));
        assertThat(row).doesNotContain("광고회원");
        assertThat(row).contains("data-groups=\"COMPANY,SELLER\"", ">정상<");
    }

    @Test
    void createRejectsDuplicatesUnknownGroupsAndInvalidInput() throws Exception {
        assertThat(post("""
                {"username":"dup-member","password":"S3cure!pass","email":"dup-member@example.com","nickname":"중복회원"}
                """, true).statusCode()).isEqualTo(201);

        assertProblem(post("""
                {"username":"DUP-MEMBER","password":"S3cure!pass","email":"other1@example.com","nickname":"다른1"}
                """, true), 409, API, "이미 사용 중인 아이디입니다.");
        assertProblem(post("""
                {"username":"dup-member2","password":"S3cure!pass","email":"DUP-MEMBER@example.com","nickname":"다른2"}
                """, true), 409, API, "이미 사용 중인 이메일입니다.");
        assertProblem(post("""
                {"username":"dup-member3","password":"S3cure!pass","email":"other3@example.com","nickname":"중복회원"}
                """, true), 409, API, "이미 사용 중인 닉네임입니다.");
        assertProblem(post("""
                {"username":"bad-group","password":"S3cure!pass","email":"bad-group@example.com","nickname":"그룹오류",
                 "groupCodes":["VIP"]}
                """, true), 400, API, "사용할 수 없는 회원그룹입니다: VIP");
        assertThat(userRepository.findByUsername("bad-group")).isEmpty();
        assertProblem(post("""
                {"username":"retired-group","password":"S3cure!pass","email":"retired-group@example.com","nickname":"종료그룹회원",
                 "groupCodes":["RETIRED"]}
                """, true), 400, API, "사용할 수 없는 회원그룹입니다: RETIRED");

        var problem = assertProblemAt(post("""
                {"username":"x","password":"short","email":"bad","nickname":"a"}
                """, true), 400, API);
        assertThat(problem.read("$.errors", Map.class)).containsKeys("username", "password", "email", "nickname");
        assertThat(problem.jsonString()).doesNotContain("short");

        // Long enough but missing a letter, a digit or a special character.
        for (var weak : List.of("aaaaaaaa", "12345678", "password1", "pass!word", "1234!@#$")) {
            var weakProblem = assertProblemAt(post("""
                    {"username":"weak-password","password":"%s","email":"weak@example.com","nickname":"약한비번"}
                    """.formatted(weak), true), 400, API);
            assertThat(weakProblem.read("$.errors", Map.class)).as(weak).containsOnlyKeys("password");
        }
    }

    @Test
    void createChecksTheNicknameBannedWordsLikeSignUp() throws Exception {
        withBannedNickname("금칙", () -> assertProblemAt(post("""
                {"username":"banned-nick","password":"S3cure!pass","email":"banned-nick@example.com","nickname":"금칙회원"}
                """, true), 400, API));
        assertThat(userRepository.findByUsername("banned-nick")).isEmpty();
    }

    @Test
    void administratorsEditEverythingButTheUsernameWithTheSignUpRules() throws Exception {
        Long id = createMember("info-member");
        createMember("info-other");

        var response = put(id, """
                {"username":"renamed","nickname":" 새닉네임 ","email":" New-Info@Example.com ","password":"N3w!password"}
                """);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(JsonPath.parse(response.body()).read("$.username", String.class)).isEqualTo(MemberMask.username("info-member"));
        var user = userRepository.findById(id).orElseThrow();
        assertThat(user.getUsername()).isEqualTo("info-member");
        assertThat(passwordEncoder.matches("N3w!password", user.getPasswordHash())).isTrue();
        var profile = profileRepository.findById(id).orElseThrow();
        assertThat(profile.getNickname()).isEqualTo("새닉네임");
        assertThat(profile.getEmail()).isEqualTo("new-info@example.com");
        var audit = auditFor("MEMBER_INFO_UPDATE", id);
        assertThat(audit.getHttpMethod()).isEqualTo("PUT");
        assertThat(audit.getPath()).isEqualTo(API + "/{id}");
        assertThat(audit.getDetail()).endsWith("changed=nickname,email,password").doesNotContain("new-info");

        // A blank password keeps the current one; nothing changed, nothing audited.
        long audits = auditRepository.count();
        assertThat(put(id, """
                {"nickname":"새닉네임","email":"new-info@example.com","password":""}
                """).statusCode()).isEqualTo(200);
        assertThat(auditRepository.count()).isEqualTo(audits);
        assertThat(passwordEncoder.matches("N3w!password", userRepository.findById(id).orElseThrow().getPasswordHash())).isTrue();

        assertProblem(put(id, """
                {"nickname":"새닉네임","email":"INFO-OTHER@example.com"}
                """), 409, API + "/" + id, "이미 사용 중인 이메일입니다.");
        assertProblem(put(id, """
                {"nickname":"info-other-nick","email":"new-info@example.com"}
                """), 409, API + "/" + id, "이미 사용 중인 닉네임입니다.");
        var invalid = assertProblemAt(put(id, """
                {"nickname":"a","email":"bad","password":"short"}
                """), 400, API + "/" + id);
        assertThat(invalid.read("$.errors", Map.class)).containsOnlyKeys("nickname", "email", "password");
        withBannedNickname("금칙", () -> assertProblemAt(put(id, """
                {"nickname":"금칙닉","email":"new-info@example.com"}
                """), 400, API + "/" + id));
        assertThat(profileRepository.findById(id).orElseThrow().getNickname()).isEqualTo("새닉네임");

        // The row shows the member masked and carries none of their details; the edit dialog reads them through
        // "개인정보 보기" (memberInfoIsShownOnlyOnRequestAndAudited).
        assertThat(row(page(), "info-member")).contains("class=\"edit-info ", ">새***</span>", ">in*********</span>",
                ">ne****@example.com</div>").doesNotContain("새닉네임", "info-member", "new-info@");
        assertThat(delete(API + "/" + id, true).statusCode()).isEqualTo(204);
        assertProblem(put(id, """
                {"nickname":"탈퇴후","email":"after@example.com"}
                """), 409, API + "/" + id, "탈퇴한 회원은 변경할 수 없습니다.");
    }

    @Test
    void groupsCanBeReplacedAddingAndRemovingCodes() throws Exception {
        Long id = createMember("group-change");

        var response = patch(id, "groups", """
                {"groupCodes":["ADVERTISER","COMPANY"]}
                """, true);
        assertThat(response.statusCode()).isEqualTo(200);
        List<String> codes = JsonPath.parse(response.body()).read("$.groups[*].code");
        assertThat(codes).containsExactly("COMPANY", "ADVERTISER");
        assertThat(groupCodesInDb(id)).containsExactly("COMPANY", "ADVERTISER");

        assertThat(patch(id, "groups", """
                {"groupCodes":["SELLER","COMPANY"]}
                """, true).statusCode()).isEqualTo(200);
        assertThat(groupCodesInDb(id)).containsExactly("COMPANY", "SELLER");

        var audit = auditFor("MEMBER_GROUP_UPDATE", id);
        assertThat(audit.getHttpMethod()).isEqualTo("PATCH");
        assertThat(audit.getPath()).isEqualTo(API + "/{id}/groups");

        assertProblem(patch(id, "groups", """
                {"groupCodes":["COMPANY","NOPE"]}
                """, true), 400, API + "/" + id + "/groups", "사용할 수 없는 회원그룹입니다: NOPE");
        assertThat(groupCodesInDb(id)).containsExactly("COMPANY", "SELLER");

        // An empty list removes every group.
        var cleared = patch(id, "groups", """
                {"groupCodes":[]}
                """, true);
        assertThat(cleared.statusCode()).isEqualTo(200);
        assertThat(groupCodesInDb(id)).isEmpty();
    }

    @Test
    void statusCanBeBlockedAndRestoredAndBlockedMembersCannotSignIn() throws Exception {
        Long id = createMember("status-change");
        // An active member signs in but is not an administrator.
        assertThat(send(request("/api/admin/settings", "status-change", "S3cure!pass")).statusCode()).isEqualTo(403);

        var blocked = patch(id, "status", """
                {"status":"BLOCKED","reason":"광고 글 반복","noEnd":true}
                """, true);
        assertThat(blocked.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(blocked.body()).read("$.status", String.class)).isEqualTo("BLOCKED");
        assertThat(userRepository.findById(id).orElseThrow().getStatus()).isEqualTo(MemberStatus.BLOCKED);
        assertThat(send(request("/api/admin/settings", "status-change", "S3cure!pass")).statusCode()).isEqualTo(401);
        assertThat(row(page(), "status-change")).contains(">차단<", "data-next=\"ACTIVE\"", ">차단 해제<");

        var audit = auditFor("MEMBER_STATUS_UPDATE", id);
        assertThat(audit.getPath()).isEqualTo(API + "/{id}/status");

        assertThat(patch(id, "status", """
                {"status":"ACTIVE"}
                """, true).statusCode()).isEqualTo(200);
        assertThat(userRepository.findById(id).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);

        assertThat(assertProblemAt(patch(id, "status", """
                {"status":"WITHDRAWN"}
                """, true), 400, API + "/" + id + "/status").read("$.errors", Map.class)).containsKey("status");
    }

    @Test
    void administratorsAndWithdrawnMembersCannotBeChanged() throws Exception {
        Long adminUserId = admin.getUser().getId();
        assertProblem(patch(adminUserId, "status", """
                {"status":"BLOCKED","reason":"광고 글 반복","noEnd":true}
                """, true), 404, API + "/" + adminUserId + "/status", "회원을 찾을 수 없습니다.");
        assertThat(userRepository.findById(adminUserId).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(patch(999_999L, "groups", """
                {"groupCodes":["COMPANY"]}
                """, true).statusCode()).isEqualTo(404);

        Long id = createMember("withdrawn-member");
        jdbcTemplate.update("update users set status = 'WITHDRAWN' where id = ?", id);
        assertProblem(patch(id, "status", """
                {"status":"ACTIVE"}
                """, true), 409, API + "/" + id + "/status", "탈퇴한 회원은 변경할 수 없습니다.");
        assertProblem(patch(id, "groups", """
                {"groupCodes":["COMPANY"]}
                """, true), 409, API + "/" + id + "/groups", "탈퇴한 회원은 변경할 수 없습니다.");
        // Withdrawn members leave the member list and show up in the withdrawn-member list instead.
        assertThat(page()).doesNotContain(">withdrawn-member</span>");
        assertThat(row(page(WITHDRAWN_PAGE), "withdrawn-member")).contains("class=\"purge-member ");
    }

    @Test
    void deletingMemberWithdrawsItAndMovesItToTheWithdrawnList() throws Exception {
        Long id = createMember("spam-member");
        assertThat(patch(id, "groups", """
                {"groupCodes":["COMPANY"]}
                """, true).statusCode()).isEqualTo(200);

        var response = delete(API + "/" + id, true);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(204);

        var user = userRepository.findById(id).orElseThrow();
        assertThat(user.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(user.getWithdrawnAt()).isNotNull();
        // Soft delete: the data stays, so the same username, email and nickname cannot sign up again.
        assertThat(profileRepository.findById(id)).isPresent();
        assertThat(groupCodesInDb(id)).containsExactly("COMPANY");
        assertProblem(post("""
                {"username":"spam-member","password":"S3cure!pass","email":"other-spam@example.com","nickname":"다른닉"}
                """, true), 409, API, "이미 사용 중인 아이디입니다.");

        var log = auditFor("MEMBER_DELETE", id);
        assertThat(log.getTargetType()).isEqualTo("MEMBER");
        assertThat(log.getHttpMethod()).isEqualTo("DELETE");
        assertThat(log.getPath()).isEqualTo("/api/admin/members/{id}");

        assertThat(page()).doesNotContain(rowOf(id));
        String row = row(page(WITHDRAWN_PAGE), "spam-member");
        assertThat(row).containsPattern("<div class=\"withdrawn-at [^\"]*\"[^>]*>탈퇴 \\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}</div>");

        assertProblem(delete(API + "/" + id, true), 409, API + "/" + id, "탈퇴한 회원은 변경할 수 없습니다.");
        Long adminUserId = admin.getUser().getId();
        assertProblem(delete(API + "/" + adminUserId, true), 404, API + "/" + adminUserId, "회원을 찾을 수 없습니다.");
        assertThat(userRepository.findById(adminUserId).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void purgingWithdrawnMemberEmptiesTheAccountAndNamesItsTracesByOneAlias() throws Exception {
        Long id = createMember("purge-member");
        assertThat(patch(id, "groups", """
                {"groupCodes":["COMPANY","SELLER"]}
                """, true).statusCode()).isEqualTo(200);
        // Audit rows of the member keep pointing at the former member; the username in their detail becomes the alias.
        Long linkedLogId = auditFor("MEMBER_GROUP_UPDATE", id).getId();
        jdbcTemplate.update("update admin_audit_logs set user_id = ?, detail = 'username=purge-member' where id = ?", id, linkedLogId);
        jdbcTemplate.update("insert into member_audit_logs (user_id, action, ip_address, user_agent, detail, created_at) "
                + "values (?, 'MEMBER_SOCIAL_LINK', '203.0.113.9', 'test', 'username=purge-member, provider=naver', ?)",
                id, java.sql.Timestamp.from(java.time.Instant.now()));

        assertProblem(purge(id, "purge-member"), 409, WITHDRAWN_API + "/" + id + "/purge",
                "탈퇴 처리된 회원만 완전 삭제할 수 있습니다. 먼저 회원 관리에서 삭제하세요.");
        assertThat(userRepository.findById(id)).isPresent();

        assertThat(delete(API + "/" + id, true).statusCode()).isEqualTo(204);
        // The member's whole username confirms it: not their number, not what the list shows, not nothing.
        for (var other : new String[]{String.valueOf(id), "pu**********", "purge-membe", "Purge-Member"}) {
            assertProblem(purge(id, other), 400, WITHDRAWN_API + "/" + id + "/purge", MemberPurgeService.OTHER_USERNAME);
        }
        assertThat(purge(id, " ").statusCode()).isEqualTo(400);
        assertThat(userRepository.findById(id).orElseThrow().getPurgedAt()).isNull();
        var response = purge(id, "purge-member");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(204);

        var former = userRepository.findById(id).orElseThrow();
        String alias = former.getUsername();
        assertThat(alias).matches("삭제된 회원\\$[a-z0-9]{4,}");
        assertThat(former.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(former.getPurgedAt()).isNotNull();
        assertThat(former.getPasswordHash()).isNull();
        assertThat(former.getLastLoginIp()).isNull();
        var profile = profileRepository.findById(id).orElseThrow();
        assertThat(profile.getNickname()).isEqualTo("purge-member-nick");
        assertThat(profile.getEmail()).isNull();
        assertThat(groupCodesInDb(id)).isEmpty();
        assertThat(jdbcTemplate.queryForObject("select user_id from admin_audit_logs where id = ?", Long.class, linkedLogId)).isEqualTo(id);
        assertThat(jdbcTemplate.queryForObject("select detail from admin_audit_logs where id = ?", String.class, linkedLogId))
                .isEqualTo("username=" + alias);
        assertThat(jdbcTemplate.queryForObject("select detail from member_audit_logs where user_id = ? and action = 'MEMBER_SOCIAL_LINK'",
                String.class, id)).isEqualTo("username=" + alias + ", provider=naver");

        var log = auditFor("MEMBER_PURGE", id);
        assertThat(log.getTargetType()).isEqualTo("MEMBER");
        assertThat(log.getPath()).isEqualTo("/api/admin/withdrawn-members/{id}/purge");
        assertThat(log.getDetail()).as("a little of the username, for who asks later").isEqualTo("username=members-admin, member=pu***");
        assertThat(log.getAdminUser().getId()).isEqualTo(admin.getId());
        assertThat(page(WITHDRAWN_PAGE)).doesNotContain(">purge-member</span>", alias);

        // Once purged, the username and email are free again; the nickname stays the former member's.
        var taken = post("""
                {"username":"purge-member","password":"S3cure!pass","email":"purge-member@example.com","nickname":"purge-member-nick"}
                """, true);
        assertThat(taken.statusCode()).isEqualTo(409);
        var again = post("""
                {"username":"purge-member","password":"S3cure!pass","email":"purge-member@example.com","nickname":"purge-again"}
                """, true);
        assertThat(again.statusCode()).as(again.body()).isEqualTo(201);
        assertThat(purge(id, alias).statusCode()).isEqualTo(409);
        Long adminUserId = admin.getUser().getId();
        assertThat(purge(adminUserId, "members-admin").statusCode()).isEqualTo(404);
        assertThat(userRepository.findById(adminUserId)).isPresent();
    }

    @Test
    void withdrawnMembersArePurgedAutomaticallyAfterTheWaitingDays() throws Exception {
        Long due = createMember("auto-purge-due");
        Long recent = createMember("auto-purge-recent");
        assertThat(delete(API + "/" + due, true).statusCode()).isEqualTo(204);
        assertThat(delete(API + "/" + recent, true).statusCode()).isEqualTo(204);
        jdbcTemplate.update("update users set withdrawn_at = ? where id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(31))), due);

        assertThat(autoPurge.period()).isEqualTo(java.time.Period.ofDays(30));
        assertThat(autoPurge.purgeDue()).isEqualTo(1);

        assertThat(userRepository.findById(due).orElseThrow().getPurgedAt()).isNotNull();
        assertThat(userRepository.findById(recent).orElseThrow().getPurgedAt()).isNull();
        var log = auditFor("MEMBER_PURGE", due);
        assertThat(log.getAdminUser()).isNull();
        assertThat(log.getDetail()).isEqualTo("system=true, auto=true");
        assertThat(autoPurge.purgeDue()).isZero();
    }

    @Test
    void withdrawnMembersAreListedNewestSignUpFirst() throws Exception {
        Long older = createMember("order-older");
        Long newer = createMember("order-newer");
        // Withdraw the newer member first: the list still follows sign-up order, not withdrawal time.
        assertThat(delete(API + "/" + newer, true).statusCode()).isEqualTo(204);
        assertThat(delete(API + "/" + older, true).statusCode()).isEqualTo(204);

        assertThat(page(WITHDRAWN_PAGE)).satisfies(inOrder("data-id=\"" + newer + "\"", "data-id=\"" + older + "\""));
    }

    @Test
    void deletingAGroupAlsoRemovesTheAclRulesThatNameIt() throws Exception {
        Long id = createGroup("ACL_GROUP", "ACL그룹");
        String insert = "insert into acl_policies (resource_type, resource_key, action, subject_type, subject_key, effect, priority, created_at)"
                + " values (?, ?, ?, ?, ?, 'ALLOW', 100, current_timestamp)";
        jdbcTemplate.update(insert, "BOARD", "free", "WRITE", "GROUP", "ACL_GROUP");
        jdbcTemplate.update(insert, "BOARD", "free", "READ", "GROUP", "ACL_GROUP");
        jdbcTemplate.update(insert, "BOARD", "free", "WRITE", "GROUP", "OTHER_GROUP");
        jdbcTemplate.update(insert, "BOARD", "free", "DELETE", "USER", "ACL_GROUP");

        assertThat(deleteGroup(id, true).statusCode()).isEqualTo(204);

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from acl_policies where subject_type = 'GROUP' and subject_key = 'ACL_GROUP'", Integer.class)).isZero();
        // Rules for other groups, and non-group subjects that happen to share the code, stay.
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from acl_policies where subject_key = 'OTHER_GROUP' or subject_type = 'USER' and subject_key = 'ACL_GROUP'",
                Integer.class)).isEqualTo(2);
        jdbcTemplate.update("delete from acl_policies where resource_type = 'BOARD' and resource_key = 'free'");
    }

    @Test
    void deletingAndPurgingNeedAnAdministratorWithCsrf() throws Exception {
        Long id = createMember("delete-csrf-target");
        assertThat(delete(API + "/" + id, false).statusCode()).isEqualTo(403);
        assertThat(send(withCsrf(request(API + "/" + id, "members-plain", PASSWORD).DELETE(), "members-plain")).statusCode())
                .isEqualTo(403);
        assertThat(userRepository.findById(id).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);

        assertThat(delete(API + "/" + id, true).statusCode()).isEqualTo(204);
        assertThat(send(purgeRequest(id, "delete-csrf-target", "members-admin")).statusCode()).isEqualTo(403);
        assertThat(send(withCsrf(purgeRequest(id, "delete-csrf-target", "members-plain"), "members-plain")).statusCode())
                .isEqualTo(403);
        assertThat(send(withCsrf(purgeRequest(id, "delete-csrf-target", null), null)).statusCode()).isEqualTo(401);
        assertThat(userRepository.findById(id)).isPresent();
    }

    @Test
    void aWithdrawnMemberIsRestoredWholeBeforeThePurge() throws Exception {
        Long id = createMember("restore-member");
        var restoreApi = WITHDRAWN_API + "/" + id + "/restore";
        assertProblem(send(withCsrf(request(restoreApi, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.noBody()),
                "members-admin")), 409, restoreApi, MemberRestoreService.NOT_WITHDRAWN);

        assertThat(delete(API + "/" + id, true).statusCode()).isEqualTo(204);
        assertThat(page(WITHDRAWN_PAGE)).as("purged by itself after the waiting days")
                .contains("완전 삭제 예정 ");
        assertThat(send(request(restoreApi, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.noBody())).statusCode())
                .as("without CSRF").isEqualTo(403);

        var restored = send(withCsrf(request(restoreApi, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.noBody()),
                "members-admin"));

        assertThat(restored.statusCode()).as(restored.body()).isEqualTo(204);
        var user = userRepository.findById(id).orElseThrow();
        assertThat(user.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(user.getWithdrawnAt()).isNull();
        assertThat(user.getUsername()).isEqualTo("restore-member");
        assertThat(profileRepository.findById(id).orElseThrow().getEmail()).isEqualTo("restore-member@example.com");
        var log = auditFor("MEMBER_RESTORE", id);
        assertThat(log.getPath()).isEqualTo("/api/admin/withdrawn-members/{id}/restore");
        assertThat(log.getAdminUser().getId()).isEqualTo(admin.getId());

        // A purged member cannot come back.
        assertThat(delete(API + "/" + id, true).statusCode()).isEqualTo(204);
        assertThat(purge(id, "restore-member").statusCode()).isEqualTo(204);
        assertProblem(send(withCsrf(request(restoreApi, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.noBody()),
                "members-admin")), 409, restoreApi, MemberRestoreService.NOT_WITHDRAWN);
    }

    @Test
    void withdrawnMembersPageHasSidebarEntryAndPurgeDialog() throws Exception {
        String html = page(WITHDRAWN_PAGE);

        assertThat(html).contains("<title>탈퇴 회원 | Javaboard</title>", "withdrawn-members-ui/withdrawn-members.js",
                "id=\"purge-dialog\"", "되돌릴 수 없습니다.", "id=\"restore-dialog\"", "id=\"purge-typed\"");
        assertThat(html).satisfies(inOrder(">ID</th>", ">닉네임 · 아이디 · 이메일</th>", ">로그인 IP</th>", ">탈퇴 · 완전 삭제 예정 · 로그인 · 가입일</th>", ">관리</th>"));
        assertThat(html).satisfies(inOrder("href=\"/admin/member-groups\"", "href=\"/admin/members\"",
                "href=\"/admin/withdrawn-members\"", "탈퇴 회원", "href=\"/admin/users\"", "href=\"/admin/audit-logs\""));
        assertThat(html).containsPattern("<a href=\"/admin/withdrawn-members\"[^>]*class=\"[^\"]*\\bactive\\b[^>]*aria-current=\"page\"");
        // Both say for how long the username and email stay taken, by the setting.
        var untilPurged = "30일 뒤 저절로 완전 삭제됩니다. 그때까지 같은 아이디·이메일로 다시 가입할 수 없습니다.";
        assertThat(html).contains(untilPurged);
        assertThat(page()).contains("id=\"delete-dialog\"", "class=\"delete-member ", untilPurged,
                "href=\"/admin/settings#setting-" + MemberAutoPurge.DAYS_KEY + "\"");

        try (var client = browser()) {
            var script = client.send(request("/admin/withdrawn-members-ui/withdrawn-members.js", "members-admin", PASSWORD).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(script.statusCode()).isEqualTo(200);
            assertThat(script.body()).contains("adminApi.client", "../api/admin/withdrawn-members", "/purge", "/restore");
        }
        var plain = send(htmlRequest(WITHDRAWN_PAGE).header(HttpHeaders.AUTHORIZATION, "Basic "
                + Base64.getEncoder().encodeToString(("members-plain:" + PASSWORD).getBytes(StandardCharsets.UTF_8))));
        assertThat(plain.statusCode()).isNotEqualTo(200);
    }

    @Test
    void onlyAdministratorsWithCsrfCanChangeMembers() throws Exception {
        var body = """
                {"username":"by-plain","password":"S3cure!pass","email":"by-plain@example.com","nickname":"일반"}
                """;
        assertThat(send(withCsrf(request(API, "members-plain", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body)), "members-plain")).statusCode()).isEqualTo(403);
        assertThat(send(withCsrf(request(API, null, null)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body)), null)).statusCode()).isEqualTo(401);
        assertProblem(post(body, false), 403, API, "요청에 대한 접근이 거부되었습니다.");
        assertThat(userRepository.findByUsername("by-plain")).isEmpty();

        Long id = createMember("csrf-target");
        assertThat(patch(id, "status", """
                {"status":"BLOCKED","reason":"광고 글 반복","noEnd":true}
                """, false).statusCode()).isEqualTo(403);
        assertThat(userRepository.findById(id).orElseThrow().getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void membersPageListsMembersOnlyWithSidebarAndModals() throws Exception {
        createMember("listed-member");
        String html = page();

        assertThat(html).contains("<title>회원 관리 | Javaboard</title>", "members-ui/members.js", "신규 회원 등록",
                "id=\"create-dialog\"", "id=\"groups-dialog\"");
        // Stacked rows in five columns: identity (nickname / username / email) and status / join date are stacked.
        assertThat(html).satisfies(inOrder(">ID</th>", ">닉네임 · 아이디 · 이메일</th>", ">회원그룹</th>",
                ">로그인 IP</th>", ">상태 · 로그인 · 가입일</th>", ">관리</th>"));
        // Nickname, username and email are masked, with "개인정보 보기" beside them and a line under the table.
        assertThat(row(html, "listed-member")).satisfies(inOrder("<span class=\"nickname ",
                "<span class=\"username ", ">li***********</span>",
                "<div class=\"email ", ">li****@example.com</div>", "class=\"reveal-info ")).contains("data-info-url=\"/api/admin/members/").doesNotContain("listed-member");
        assertThat(html).contains("members-ui/member-info.js", "class=\"member-info-note ");
        assertThat(html).contains("가입 <span class=\"joined-time\">****-**-** **:**</span>");
        assertThat(html).doesNotContain("colspan=\"8\"");
        // Member menus are grouped together, then the admin menus (admin accounts, audit log).
        assertThat(html).satisfies(inOrder("href=\"/admin/dashboard\"", "href=\"/admin/settings\"",
                "href=\"/admin/member-groups\"", "회원그룹 관리", "href=\"/admin/members\"", "회원 관리",
                "href=\"/admin/users\"", "관리자 관리", "href=\"/admin/audit-logs\"", "관리자 감사 로그"));
        assertThat(html).containsPattern("<a href=\"/admin/members\"[^>]*class=\"[^\"]*\\bactive\\b[^>]*aria-current=\"page\"");
        // The forms offer active groups only, none preselected.
        assertThat(html).contains("name=\"groupCodes\" value=\"COMPANY\"").doesNotContain("value=\"RETIRED\"");
        assertThat(html).doesNotContainPattern("name=\"groupCodes\"[^>]*checked");

        assertThat(html).contains(rowOf(userRepository.findByUsername("listed-member").orElseThrow().getId()),
                        rowOf(userRepository.findByUsername("members-plain").orElseThrow().getId()))
                .doesNotContain("<tr class=\"member-row align-middle hover:bg-slate-50/60\" " + rowOf(admin.getUser().getId()));

        try (var client = browser()) {
            var script = client.send(request("/admin/members-ui/members.js", "members-admin", PASSWORD).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(script.statusCode()).isEqualTo(200);
            assertThat(script.body()).contains("adminApi.client", "../api/admin/members", "PATCH", "adminNotice.reloadWith");
        }
    }

    @Test
    void noticesAreTheSameBoxAsOnTheSite() throws Exception {
        String html = page();

        // The site's toast first, then what the admin scripts call, then the page's own scripts.
        assertThat(html).satisfies(inOrder("/admin/common-ui/admin.css", "/site-ui/toast.js", "/admin/common-ui/notice.js",
                "members-ui/members.js"));

        try (var client = browser()) {
            var script = client.send(request("/admin/common-ui/notice.js", "members-admin", PASSWORD).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(script.statusCode()).isEqualTo(200);
            assertThat(script.body()).contains("window.adminNotice", "sessionStorage", "window.javaboardToast(message, near)");
        }
    }

    @Test
    void formLoginRecordsLastLoginTimeAndAddressShownAboveJoinDate() throws Exception {
        Long adminUserId = admin.getUser().getId();
        jdbcTemplate.update("update users set last_login_at = null, last_login_ip = null where id = ?", adminUserId);

        page(); // signs in through the login form
        var signedIn = userRepository.findById(adminUserId).orElseThrow();
        assertThat(signedIn.getLastLoginAt()).isNotNull();
        assertThat(signedIn.getLastLoginIp()).isEqualTo("127.0.0.1");

        // A password sent with a request (HTTP Basic) signs nobody in: the site takes the sign-in form only.
        Long plainId = userRepository.findByUsername("members-plain").orElseThrow().getId();
        jdbcTemplate.update("update users set last_login_at = null, last_login_ip = null where id = ?", plainId);
        assertThat(send(request("/my/points").header(HttpHeaders.AUTHORIZATION, "Basic " + Base64.getEncoder()
                .encodeToString(("members-plain:" + PASSWORD).getBytes(StandardCharsets.UTF_8)))).statusCode()).isEqualTo(401);
        assertThat(userRepository.findById(plainId).orElseThrow().getLastLoginAt()).isNull();

        Long id = createMember("last-login-member");
        String before = row(page(), "last-login-member");
        assertThat(before).contains("로그인 기록 없음", "class=\"no-login-ip ").doesNotContain("class=\"last-login-ip ");

        jdbcTemplate.update("update users set last_login_at = timestamp '2026-11-30 09:15:42', last_login_ip = '203.0.113.7' where id = ?", id);
        String after = row(page(), "last-login-member");
        // The IP has its own column, ahead of the status / login time / join date column.
        assertThat(after).satisfies(inOrder("<span class=\"last-login-ip ", ">203.0.113.*</span>", "</td>",
                "member-status-badge", "<div class=\"last-login ", "로그인 <span class=\"last-login-at\">****-**-** **:**</span>",
                "<div class=\"joined-at ", "가입 "));
        assertThat(after).doesNotContain("2026-11-30", "09:15", "로그인 기록 없음", "class=\"no-login-ip ");
    }

    @Test
    void memberInfoIsShownOnlyOnRequestAndAudited() throws Exception {
        Long id = createMember("reveal-member");
        jdbcTemplate.update("update users set last_login_ip = '198.51.100.23', last_login_at = timestamp '2026-11-30 09:15:42' where id = ?", id);
        assertThat(row(page(), "reveal-member")).contains(">198.51.100.*</span>")
                .doesNotContain("reveal-member", "198.51.100.23", "2026-11-30");

        // Every request is audited with the member's id only, never the values.
        int before = auditRepository.findAll().size();
        var shown = info(API + "/" + id + "/info", "members-admin", true);
        assertThat(shown.statusCode()).as(shown.body()).isEqualTo(200);
        var json = JsonPath.parse(shown.body());
        assertThat(json.read("$.username", String.class)).isEqualTo("reveal-member");
        assertThat(json.read("$.nickname", String.class)).isEqualTo("reveal-member-nick");
        assertThat(json.read("$.email", String.class)).isEqualTo("reveal-member@example.com");
        assertThat(json.read("$.lastLoginIp", String.class)).isEqualTo("198.51.100.23");
        assertThat(json.read("$.lastLoginAt", String.class)).isEqualTo("2026-11-30 09:15:42");
        assertThat(json.read("$.createdAt", String.class)).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");
        assertThat(info(API + "/" + id + "/info", "members-admin", true).statusCode()).isEqualTo(200);
        var views = auditRepository.findAll().stream()
                .filter(log -> "MEMBER_INFO_VIEW".equals(log.getAction()) && String.valueOf(id).equals(log.getTargetId())).toList();
        assertThat(views).hasSize(2);
        assertThat(auditRepository.findAll()).hasSize(before + 2);
        assertThat(views.getFirst().getPath()).isEqualTo("/api/admin/members/{id}/info");
        assertThat(views.getFirst().getDetail()).isEqualTo("username=members-admin");

        // The edit dialog reads the same under a name of its own, also right after "개인정보 보기".
        var edited = info(API + "/" + id + "/info/edit", "members-admin", true);
        assertThat(edited.statusCode()).isEqualTo(200);
        assertThat(edited.body()).isEqualTo(shown.body());
        assertThat(auditFor("MEMBER_INFO_EDIT_VIEW", id).getPath()).isEqualTo("/api/admin/members/{id}/info/edit");
        assertThat(auditRepository.findAll()).hasSize(before + 3);
        assertThat(info(API + "/" + id + "/info/edit", "members-admin", false).statusCode()).isEqualTo(403);

        // A change needs the CSRF token, and an administrator who may only look at the menu cannot see members whole.
        assertThat(info(API + "/" + id + "/info", "members-admin", false).statusCode()).isEqualTo(403);
        if (userRepository.findByUsername("members-reader").isEmpty()) {
            var reader = adminUserRepository.save(new AdminUser(
                    userRepository.save(new User("members-reader", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
            aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "members", AclPermission.READ,
                    AclSubjectType.ADMIN, String.valueOf(reader.getId())));
        }
        assertThat(info(API + "/" + id + "/info", "members-reader", true).statusCode()).isEqualTo(403);
        assertThat(info(API + "/" + id + "/info/edit", "members-reader", true).statusCode()).isEqualTo(403);

        // Each list shows only its own members; administrators are not members.
        assertThat(info(WITHDRAWN_API + "/" + id + "/info", "members-admin", true).statusCode()).isEqualTo(404);
        assertThat(info(API + "/" + admin.getUser().getId() + "/info", "members-admin", true).statusCode()).isEqualTo(404);
        assertThat(delete(API + "/" + id, true).statusCode()).isEqualTo(204);
        assertThat(info(API + "/" + id + "/info", "members-admin", true).statusCode()).isEqualTo(404);
        assertThat(row(page(WITHDRAWN_PAGE), "reveal-member")).contains(">re***********</span>", "class=\"reveal-info ",
                "data-info-url=\"/api/admin/withdrawn-members/" + id + "/info\"", ">****-**-** **:**</span>").doesNotContain("reveal-member@", "2026-11-30");
        var withdrawn = info(WITHDRAWN_API + "/" + id + "/info", "members-admin", true);
        assertThat(withdrawn.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(withdrawn.body()).read("$.email", String.class)).isEqualTo("reveal-member@example.com");
        assertThat(auditFor("WITHDRAWN_MEMBER_INFO_VIEW", id).getPath()).isEqualTo("/api/admin/withdrawn-members/{id}/info");
    }

    @Test
    void masksKeepTheStartAndHideTheRest() {
        assertThat(MemberMask.nickname("서버장인")).isEqualTo("서***");
        assertThat(MemberMask.nickname("김")).isEqualTo("**");
        assertThat(MemberMask.username("server_lee")).isEqualTo("se********");
        assertThat(MemberMask.username("abc")).isEqualTo("ab**");
        assertThat(MemberMask.email("lee.server@naver.com")).isEqualTo("le****@naver.com");
        assertThat(MemberMask.email("a@b.kr")).isEqualTo("****@b.kr");
        assertThat(MemberMask.ip("121.140.33.208")).isEqualTo("121.140.33.*");
        assertThat(MemberMask.ip("2001:db8:85a3:8d3:1319:8a2e:370:7348")).isEqualTo("2001:db8:85a3:*");
        assertThat(MemberMask.ip("weird")).isEqualTo("*");
        assertThat(MemberMask.email(null)).isNull();
    }

    private HttpResponse<String> info(String path, String username, boolean csrf) throws Exception {
        var request = request(path, username, PASSWORD).POST(HttpRequest.BodyPublishers.noBody());
        return send(csrf ? withCsrf(request, username) : request);
    }

    @Test
    void membersPageIsPagedByTheAdminPageSizeSetting() throws Exception {
        Long newest = null;
        for (int i = 1; i <= 5; i++) {
            newest = createMember("paged-member-" + i);
        }
        jdbcTemplate.update("update site_settings set setting_value = '2' where setting_key = ?", AdminListSettings.PAGE_SIZE_KEY);
        try {
            String first = page();
            assertThat(Pattern.compile("<tr class=\"member-row ").matcher(first).results().count()).isEqualTo(2);
            assertThat(first).contains(rowOf(newest)).contains("href=\"/admin/members?page=2\"");
            String second = page(PAGE + "?page=2");
            assertThat(second).doesNotContain(rowOf(newest));
            assertThat(Pattern.compile("<tr class=\"member-row ").matcher(second).results().count()).isEqualTo(2);

            // Every way to a page shows the same rows as reading by position: "다음" and "이전" read from the ids
            // of the page seen, the last page from the oldest.
            var expected = jdbcTemplate.queryForList("select u.id from users u where u.status <> 'WITHDRAWN' "
                    + "and not exists (select 1 from admin_users a where a.user_id = u.id and (a.is_active = true or a.appointed = false)) "
                    + "order by u.id desc", Long.class);
            int pages = (expected.size() + 1) / 2;
            assertThat(pages).isGreaterThan(2);
            assertThat(rowIds(first)).isEqualTo(expected.subList(0, 2));
            var next = linkTo(first, "next");
            assertThat(next).contains("older=");
            var viaNext = page(next);
            assertThat(rowIds(viaNext)).isEqualTo(rowIds(second)).isEqualTo(expected.subList(2, 4));
            var back = linkTo(viaNext, "prev");
            assertThat(back).contains("newer=");
            assertThat(rowIds(page(back))).isEqualTo(expected.subList(0, 2));
            var lastPage = page(PAGE + "?page=" + pages);
            assertThat(rowIds(lastPage)).isEqualTo(expected.subList((pages - 1) * 2, expected.size()));
            assertThat(rowIds(page(PAGE + "?page=" + (pages - 1)))).isEqualTo(expected.subList((pages - 2) * 2, (pages - 1) * 2));
        } finally {
            jdbcTemplate.update("update site_settings set setting_value = ? where setting_key = ?",
                    String.valueOf(AdminListSettings.DEFAULT_PAGE_SIZE), AdminListSettings.PAGE_SIZE_KEY);
        }
    }

    /** The members of a list page, by id: the list shows usernames masked. */
    private static List<Long> rowIds(String html) {
        return Pattern.compile("<tr class=\"member-row [^\"]*\" data-id=\"(\\d+)\">").matcher(html).results()
                .map(match -> Long.valueOf(match.group(1))).toList();
    }

    private static String rowOf(Long id) {
        return "data-id=\"" + id + "\"";
    }

    /** The address of the page link with {@code rel} ("next", "prev"). */
    private static String linkTo(String html, String rel) {
        var match = Pattern.compile("<a rel=\"" + rel + "\"\\s+href=\"([^\"]+)\"").matcher(html);
        assertThat(match.find()).as("a %s link", rel).isTrue();
        return match.group(1).replace("&amp;", "&");
    }

    @Test
    void deactivatedGroupsStayOnMembersButCannotBeAssigned() throws Exception {
        var group = createGroup("SPRING_EVENT", "봄 이벤트");
        Long id = createMember("event-member");
        assertThat(patch(id, "groups", """
                {"groupCodes":["COMPANY","SPRING_EVENT"]}
                """, true).statusCode()).isEqualTo(200);

        assertThat(putGroup(group, """
                {"name":"봄 이벤트","active":false}
                """, true).statusCode()).isEqualTo(200);
        // The member keeps the deactivated group when its active groups are replaced.
        var response = patch(id, "groups", """
                {"groupCodes":["SELLER"]}
                """, true);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(groupCodesInDb(id)).containsExactly("SELLER", "SPRING_EVENT");
        assertThat(JsonPath.parse(response.body()).<List<Boolean>>read("$.groups[*].active")).containsExactly(true, false);
        assertProblem(patch(id, "groups", """
                {"groupCodes":["SPRING_EVENT"]}
                """, true), 400, API + "/" + id + "/groups", "사용할 수 없는 회원그룹입니다: SPRING_EVENT");

        String row = row(page(), "event-member");
        assertThat(row).containsPattern("class=\"member-group-badge[^\"]*line-through[^>]*data-code=\"SPRING_EVENT\"");
    }

    @Test
    void theMemberListLinksToEachMembersPointHistoryById() throws Exception {
        Long id = createMember("points-link");
        assertThat(page()).contains("href=\"/admin/points?memberId=" + id + "\"").doesNotContain("points-link");
        var points = send(request("/admin/points?memberId=" + id, "members-admin", PASSWORD).header("Accept", "text/html"));
        assertThat(points.statusCode()).isEqualTo(200);
        assertThat(points.body()).contains("placeholder=\"p***************\"").doesNotContain("points-link");
        assertThat(send(request("/admin/points?memberId=999999", "members-admin", PASSWORD).header("Accept", "text/html"))
                .statusCode()).isEqualTo(404);
    }

    @Test
    void adminSetsTheEmailVerifiedStateAndUnlinksSns() throws Exception {
        Long id = createMember("acct-verify");
        oauthLinks.save(new com.javaboard.domain.member.UserOAuthAccount(userRepository.findById(id).orElseThrow(),
                "naver", "acct-verify-naver", "ac***@naver.com"));
        var account = JsonPath.parse(send(request(API + "/" + id + "/account", "members-admin", PASSWORD)).body());
        assertThat(account.read("$.emailVerified", Boolean.class)).isFalse();
        assertThat(account.read("$.hasPassword", Boolean.class)).isTrue();
        assertThat(account.read("$.links[?(@.provider == 'naver')].linked", List.class)).containsExactly(true);

        assertThat(verified(id, "true", false).statusCode()).isEqualTo(403);
        var changed = verified(id, "true", true);
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(changed.body()).read("$.emailVerifiedAt", String.class)).isNotBlank();
        assertThat(profileRepository.findById(id).orElseThrow().getEmailVerified()).isTrue();
        assertThat(auditFor("MEMBER_EMAIL_VERIFIED_SET", id).getDetail()).endsWith("verified=true");
        assertThat(verified(id, "true", true).statusCode()).isEqualTo(200);
        assertThat(auditCount("MEMBER_EMAIL_VERIFIED_SET", id)).isEqualTo(1);
        assertThat(verified(id, "false", true).statusCode()).isEqualTo(200);
        assertThat(profileRepository.findById(id).orElseThrow().getEmailVerifiedAt()).isNull();

        assertThat(delete(API + "/" + id + "/social/naver", false).statusCode()).isEqualTo(403);
        var unlinked = delete(API + "/" + id + "/social/naver", true);
        assertThat(unlinked.statusCode()).isEqualTo(200);
        assertThat(oauthLinks.findByUser_IdAndProvider(id, "naver")).isEmpty();
        assertThat(auditFor("MEMBER_SOCIAL_ADMIN_UNLINK", id).getDetail()).endsWith("provider=naver");
        assertThat(delete(API + "/" + id + "/social/naver", true).statusCode()).isEqualTo(404);
    }

    @Test
    void administratorsAlsoUnlinkThePasswordlessMembersLastSns() throws Exception {
        Long id = createMember("acct-sns-only");
        var user = userRepository.findById(id).orElseThrow();
        user.setPasswordHash(null);
        userRepository.save(user);
        oauthLinks.save(new com.javaboard.domain.member.UserOAuthAccount(user, "kakao", "acct-sns-only-kakao", null));
        assertThat(delete(API + "/" + id + "/social/kakao", true).statusCode()).isEqualTo(200);
        assertThat(oauthLinks.findByUser_IdAndProvider(id, "kakao")).isEmpty();
        assertThat(auditFor("MEMBER_SOCIAL_ADMIN_UNLINK", id).getDetail()).endsWith("provider=kakao");
    }

    /** Administrators made on the server have no email, and are members once dismissed. */
    @Test
    void aMemberWhoNeverHadAnEmailIsSavedWithoutOne() throws Exception {
        Long id = members().member("no-email-member", PASSWORD, "이메일없음").getId();
        assertThat(put(id, "{\"nickname\":\"이메일없음2\",\"email\":\"\",\"nicknameBefore\":\"이메일없음\",\"emailBefore\":\"\"}")
                .statusCode()).isEqualTo(200);
        var saved = profileRepository.findById(id).orElseThrow();
        assertThat(saved.getNickname()).isEqualTo("이메일없음2");
        assertThat(saved.getEmail()).isNull();
        assertThat(auditFor("MEMBER_INFO_UPDATE", id).getDetail()).endsWith("changed=nickname");
        assertThat(verified(id, "true", true).statusCode()).isEqualTo(400);

        // Once there is one it can be changed, not emptied.
        assertThat(put(id, "{\"nickname\":\"이메일없음2\",\"email\":\"no-email@example.com\"}").statusCode()).isEqualTo(200);
        var emptied = put(id, "{\"nickname\":\"이메일없음2\",\"email\":\"\",\"emailBefore\":\"no-email@example.com\"}");
        assertThat(emptied.statusCode()).isEqualTo(400);
        assertThat(JsonPath.parse(emptied.body()).read("$.detail", String.class)).isEqualTo("이메일을 입력하세요.");
        // A dialog opened before the email was there leaves it.
        assertThat(put(id, "{\"nickname\":\"이메일없음2\",\"email\":\"\",\"nicknameBefore\":\"이메일없음2\",\"emailBefore\":\"\"}")
                .statusCode()).isEqualTo(200);
        assertThat(profileRepository.findById(id).orElseThrow().getEmail()).isEqualTo("no-email@example.com");
    }

    @Test
    void aDismissedAdministratorWithoutANicknameGetsOne() throws Exception {
        var admin = members().admin("no-profile-member", PASSWORD, AdminRole.ADMIN);
        admin.setAppointed(true);
        admin.setIsActive(false);
        adminUserRepository.save(admin);
        Long id = admin.getUser().getId();
        assertThat(send(request(API + "/" + id + "/account", "members-admin", PASSWORD)).statusCode()).isEqualTo(200);
        assertThat(put(id, "{\"nickname\":\"no-profile-member\",\"email\":\"\"}").statusCode()).isEqualTo(400);
        assertThat(put(id, "{\"nickname\":\"새 이름표\",\"email\":\"\",\"nicknameBefore\":\"\",\"emailBefore\":\"\"}")
                .statusCode()).isEqualTo(200);
        assertThat(profileRepository.findById(id).orElseThrow().getNickname()).isEqualTo("새 이름표");
    }

    @Test
    void theEditDialogLinksToTheMembersSignInsById() throws Exception {
        Long id = createMember("acct-signins");
        assertThat(page()).contains("id=\"info-sign-ins\"").contains("data-base=\"/admin/security-logs?member=\"");
        var log = send(request("/admin/security-logs?member=" + id, "members-admin", PASSWORD).header("Accept", "text/html"));
        assertThat(log.statusCode()).isEqualTo(200);
        assertThat(log.body()).contains("placeholder=\"ac**********\"", "name=\"member\" value=\"" + id + "\"")
                .doesNotContain("acct-signins");
    }

    private HttpResponse<String> verified(Long id, String value, boolean csrf) throws Exception {
        var request = request(API + "/" + id + "/email-verified", "members-admin", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString("{\"verified\":" + value + "}"));
        return send(csrf ? withCsrf(request, "members-admin") : request);
    }

    private long auditCount(String action, Long memberId) {
        return auditRepository.findAll().stream()
                .filter(log -> action.equals(log.getAction()) && String.valueOf(memberId).equals(log.getTargetId())).count();
    }

    @Test
    void adminCreatesAndEditsGroupsButCannotChangeTheCode() throws Exception {
        var response = sendGroup(request(GROUPS_API, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.ofString("""
                {"code":" vip_gold ","name":" VIP 골드 ","description":"  "}
                """)), true);
        assertThat(response.statusCode()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        assertThat(json.read("$.code", String.class)).isEqualTo("VIP_GOLD");
        assertThat(json.read("$.name", String.class)).isEqualTo("VIP 골드");
        assertThat(json.read("$.description", String.class)).isNull();
        assertThat(json.read("$.active", Boolean.class)).isTrue();
        assertThat(json.read("$.memberCount", Long.class)).isZero();
        Long id = json.read("$.id", Long.class);
        assertThat(auditFor("GROUP_CREATE", id).getPath()).isEqualTo(GROUPS_API);

        var updated = putGroup(id, """
                {"code":"CHANGED","name":"VIP 플래티넘","description":"최상위 회원","active":true}
                """, true);
        assertThat(updated.statusCode()).isEqualTo(200);
        var group = groupRepository.findById(id).orElseThrow();
        assertThat(group.getCode()).isEqualTo("VIP_GOLD");
        assertThat(group.getName()).isEqualTo("VIP 플래티넘");
        assertThat(group.getDescription()).isEqualTo("최상위 회원");
        assertThat(auditFor("GROUP_UPDATE", id).getPath()).isEqualTo(GROUPS_API + "/{id}");

        assertProblem(sendGroup(request(GROUPS_API, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.ofString("""
                {"code":"VIP_GOLD","name":"다른 이름"}
                """)), true), 409, GROUPS_API, "이미 사용 중인 그룹 코드입니다.");
        assertProblem(sendGroup(request(GROUPS_API, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.ofString("""
                {"code":"VIP_OTHER","name":"VIP 플래티넘"}
                """)), true), 409, GROUPS_API, "이미 사용 중인 그룹 이름입니다.");
        // Without a code the group gets the next free one.
        assertThat(sendGroup(request(GROUPS_API, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.ofString("""
                {"code":"GROUP_1","name":"손수 정한 코드"}
                """)), true).statusCode()).isEqualTo(201);
        var uncoded = sendGroup(request(GROUPS_API, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.ofString("""
                {"code":" ","name":"코드 없이"}
                """)), true);
        assertThat(uncoded.statusCode()).as(uncoded.body()).isEqualTo(201);
        assertThat(JsonPath.parse(uncoded.body()).read("$.code", String.class)).isEqualTo("GROUP_2");
        assertProblem(putGroup(id, """
                {"name":"기업회원","active":true}
                """, true), 409, GROUPS_API + "/" + id, "이미 사용 중인 그룹 이름입니다.");
        var invalid = assertProblemAt(sendGroup(request(GROUPS_API, "members-admin", PASSWORD)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"code":"1bad","name":""}
                        """)), true), 400, GROUPS_API);
        assertThat(invalid.read("$.errors", Map.class)).containsKeys("code", "name");
        assertThat(putGroup(999_999L, """
                {"name":"없음","active":true}
                """, true).statusCode()).isEqualTo(404);
    }

    @Test
    void adminMovesGroupsUpAndDown() throws Exception {
        var first = createGroup("ORDER_A", "순서 가");
        var second = createGroup("ORDER_B", "순서 나");
        assertThat(order()).containsSubsequence(first, second); // a list, not text

        assertThat(moveGroup(second, "UP", true).statusCode()).isEqualTo(204);
        assertThat(order()).containsSubsequence(second, first); // a list, not text
        assertThat(groupsPage()).satisfies(inOrder("순서 나", "순서 가"));
        assertThat(auditFor("GROUP_PLACE", second).getPath()).isEqualTo(GROUPS_API + "/{id}/place");

        assertThat(moveGroup(second, "DOWN", false).statusCode()).isEqualTo(403);
        assertThat(order()).containsSubsequence(second, first); // a list, not text
        assertThat(assertProblemAt(moveGroup(second, null, true), 400, GROUPS_API + "/" + second + "/place")
                .read("$.errors", Map.class)).containsKeys("direction");
        assertThat(moveGroup(999_999L, "UP", true).statusCode()).isEqualTo(404);
        assertThat(groupsPage()).contains("class=\"move-item ", "data-direction=\"UP\"");
    }

    private java.util.List<Long> order() {
        return groupRepository.findAllByOrderBySortOrderAscIdAsc().stream().map(group -> group.getId()).toList();
    }

    private HttpResponse<String> moveGroup(Long id, String direction, boolean csrf) throws Exception {
        var body = direction == null ? "{}" : "{\"direction\":\"" + direction + "\"}";
        return sendGroup(request(GROUPS_API + "/" + id + "/place", "members-admin", PASSWORD)
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body)), csrf);
    }

    @Test
    void groupsWithMembersCannotBeDeleted() throws Exception {
        var used = createGroup("USED_GROUP", "사용중 그룹");
        var unused = createGroup("UNUSED_GROUP", "미사용 그룹");
        Long member = createMember("group-holder");
        assertThat(patch(member, "groups", """
                {"groupCodes":["USED_GROUP"]}
                """, true).statusCode()).isEqualTo(200);

        assertProblem(deleteGroup(used, true), 409, GROUPS_API + "/" + used,
                "소속 회원이 있는 그룹은 삭제할 수 없습니다. 회원에게서 그룹을 먼저 빼거나 사용을 끄세요.");
        assertThat(groupRepository.existsById(used)).isTrue();
        assertThat(deleteGroup(unused, true).statusCode()).isEqualTo(204);
        assertThat(groupRepository.existsById(unused)).isFalse();
        assertThat(auditFor("GROUP_DELETE", unused).getHttpMethod()).isEqualTo("DELETE");
        assertThat(deleteGroup(unused, true).statusCode()).isEqualTo(404);

        createGroup("FREE_GROUP", "빈 그룹");
        String html = groupsPage();
        String usedRow = groupRow(html, "USED_GROUP");
        assertThat(usedRow).containsPattern("class=\"member-count[^>]*>\\s*<a [^>]*href=\"/admin/members\\?group=" + used + "\"[^>]*>1<");
        assertThat(usedRow).containsPattern("class=\"delete-group[^>]*disabled=\"disabled\"");
        assertThat(groupRow(html, "FREE_GROUP")).doesNotContainPattern("class=\"delete-group[^>]*disabled=\"disabled\"");
    }

    @Test
    void groupApisRequireAnAdministratorAndCsrf() throws Exception {
        var body = """
                {"code":"NO_ACCESS","name":"권한없음"}
                """;
        assertThat(send(withCsrf(request(GROUPS_API, "members-plain", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body)), "members-plain")).statusCode()).isEqualTo(403);
        assertThat(sendGroup(request(GROUPS_API, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.ofString(body)), false)
                .statusCode()).isEqualTo(403);
        assertThat(groupRepository.existsByCode("NO_ACCESS")).isFalse();
        var group = createGroup("CSRF_GROUP", "CSRF 그룹");
        assertThat(deleteGroup(group, false).statusCode()).isEqualTo(403);
        assertThat(groupRepository.existsById(group)).isTrue();
        assertThat(location(send(request("/admin/member-groups", "members-plain", PASSWORD)
                .setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE)))).isEqualTo(ADMIN_LOGIN + "?next=/admin/member-groups");
    }

    @Test
    void groupsPageListsAllGroupsWithSidebar() throws Exception {
        String html = groupsPage();
        assertThat(html).contains("<title>회원그룹 관리 | Javaboard</title>", "member-groups-ui/member-groups.js", "신규 그룹 등록",
                "id=\"group-dialog\"", "id=\"delete-dialog\"", "코드", "이름", "설명", "회원 수");
        assertThat(html).containsPattern("<a href=\"/admin/member-groups\"[^>]*class=\"[^\"]*\\bactive\\b[^>]*aria-current=\"page\"");
        assertThat(groupRow(html, "COMPANY")).contains("기업회원", ">켜짐<");
        assertThat(groupRow(html, "RETIRED")).contains("종료그룹", ">꺼짐<", "data-active=\"false\"");
    }

    private Long createGroup(String code, String name) throws Exception {
        var response = sendGroup(request(GROUPS_API, "members-admin", PASSWORD).POST(HttpRequest.BodyPublishers.ofString("""
                {"code":"%s","name":"%s"}
                """.formatted(code, name))), true);
        assertThat(response.statusCode()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private HttpResponse<String> putGroup(Long id, String body, boolean csrf) throws Exception {
        return sendGroup(request(GROUPS_API + "/" + id, "members-admin", PASSWORD)
                .PUT(HttpRequest.BodyPublishers.ofString(body)), csrf);
    }

    private HttpResponse<String> deleteGroup(Long id, boolean csrf) throws Exception {
        return sendGroup(request(GROUPS_API + "/" + id, "members-admin", PASSWORD).DELETE(), csrf);
    }

    private HttpResponse<String> sendGroup(HttpRequest.Builder request, boolean csrf) throws Exception {
        request.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        return send(csrf ? withCsrf(request, "members-admin") : request);
    }

    private String groupsPage() throws Exception {
        return page("/admin/member-groups");
    }

    private static String groupRow(String html, String code) {
        var matcher = Pattern.compile("<tr class=\"group-row\"(?:(?!</tr>).)*?<span class=\"group-code\">"
                + Pattern.quote(code) + "</span>.*?</tr>", Pattern.DOTALL).matcher(html);
        assertThat(matcher.find()).as("row for " + code).isTrue();
        return matcher.group();
    }

    private List<String> groupCodesInDb(Long userId) {
        return membershipRepository.findAllByUser_IdInOrderByGroup_IdAsc(List.of(userId)).stream()
                .map(membership -> membership.getGroup().getCode()).toList();
    }

    private Long createMember(String username) throws Exception {
        var response = post("""
                {"username":"%s","password":"S3cure!pass","email":"%s@example.com","nickname":"%s-nick"}
                """.formatted(username, username, username), true);
        assertThat(response.statusCode()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    private String page() throws Exception {
        return page(PAGE);
    }

    private String page(String path) throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "members-admin");
            var response = client.send(htmlRequest(path).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            return unversioned(response.body());
        }
    }

    /** The member's row, found by id: the list shows the username masked. */
    private String row(String html, String username) {
        var id = userRepository.findByUsername(username).orElseThrow().getId();
        var matcher = Pattern.compile("<tr class=\"member-row [^\"]*\" data-id=\"" + id + "\">.*?</tr>",
                Pattern.DOTALL).matcher(html);
        assertThat(matcher.find()).as("row for " + username).isTrue();
        return matcher.group();
    }

    private AdminAuditLog auditFor(String action, Long memberId) {
        return auditRepository.findAll().stream()
                .filter(log -> action.equals(log.getAction()) && String.valueOf(memberId).equals(log.getTargetId()))
                .findFirst().orElseThrow();
    }

    private HttpResponse<String> post(String body, boolean csrf) throws Exception {
        var request = request(API, "members-admin", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        return send(csrf ? withCsrf(request, "members-admin") : request);
    }

    private HttpResponse<String> put(Long id, String body) throws Exception {
        var request = request(API + "/" + id, "members-admin", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .PUT(HttpRequest.BodyPublishers.ofString(body));
        return send(withCsrf(request, "members-admin"));
    }

    /** Sets the nickname banned words for the duration of {@code check}. */
    private void withBannedNickname(String words, ThrowingRunnable check) throws Exception {
        var key = WordFilterList.NICKNAME.settingKey();
        jdbcTemplate.update("update site_settings set setting_value = ? where setting_key = ?", words, key);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
        try {
            check.run();
        } finally {
            jdbcTemplate.update("update site_settings set setting_value = ? where setting_key = ?",
                    WordFilterList.NICKNAME.defaultWords(), key);
            settingCache.onSaved(new SiteSettingChangedEvent(key));
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private HttpResponse<String> patch(Long id, String part, String body, boolean csrf) throws Exception {
        var request = request(API + "/" + id + "/" + part, "members-admin", PASSWORD)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body));
        return send(csrf ? withCsrf(request, "members-admin") : request);
    }

    private HttpResponse<String> purge(Long id, String username) throws Exception {
        return send(withCsrf(purgeRequest(id, username, "members-admin"), "members-admin"));
    }

    private HttpRequest.Builder purgeRequest(Long id, String username, String admin) {
        return request(WITHDRAWN_API + "/" + id + "/purge", admin, admin == null ? null : PASSWORD)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"" + username + "\"}"));
    }

    private HttpResponse<String> delete(String path, boolean csrf) throws Exception {
        var request = request(path, "members-admin", PASSWORD).DELETE();
        return send(csrf ? withCsrf(request, "members-admin") : request);
    }

    private HttpRequest.Builder withCsrf(HttpRequest.Builder request, String username) throws Exception {
        return withCsrf(request, username, PASSWORD);
    }

    private void login(HttpClient client, String username) throws Exception {
        login(client, username, PASSWORD);
    }
}
