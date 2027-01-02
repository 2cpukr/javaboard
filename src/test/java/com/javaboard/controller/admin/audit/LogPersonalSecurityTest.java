package com.javaboard.controller.admin.audit;

import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditOrigin;
import com.javaboard.domain.audit.BoardAuditLog;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import com.javaboard.repository.audit.MemberAuditLogRepository;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: the member, board and security logs show usernames and IP addresses masked, in the page and in "더보기",
 * and find them only when typed whole; "개인정보 보기" shows one row's, which needs the menu's MANAGE, is audited without
 * the values and counts with the members an administrator looked up. Usernames start with "logmask-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LogPersonalSecurityTest extends WebIntegrationTest {

    private static final String PASSWORD = "LogMask!pass1";
    private static final String READER = "logmask-reader";
    private static final String MANAGER = "logmask-manager";
    private static final String MEMBER = "logmask-somebody";
    private static final String MEMBER_IP = "203.0.113.77";
    private static final String VISITOR_IP = "198.51.100.23";
    private static final List<String> MENUS = List.of("member-audit-logs", "board-audit-logs", "security-logs");

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private PasswordEncoder encoder;
    @Autowired private AdminAuditLogRepository adminLogs;
    @Autowired private MemberAuditLogRepository memberLogs;
    @Autowired private BoardAuditLogRepository boardLogs;
    @Autowired private SecurityAuditLogRepository securityLogs;
    @Autowired private OpenedPersonal opened;

    private Long member;
    private AdminUser manager;
    private Map<String, Long> rows;
    private Long refused;

    @BeforeAll
    void seed() {
        var somebody = users.save(new User(MEMBER, "x"));
        member = somebody.getId();
        allow(admin(READER), AclPermission.READ);
        manager = admin(MANAGER);
        allow(manager, AclPermission.READ);
        allow(manager, AclPermission.MANAGE);
        var origin = new AuditOrigin(MEMBER_IP, "agent");
        var detail = "username=" + MEMBER + ", provider=naver";
        rows = Map.of(
                "member-audit-logs", memberLogs.save(new MemberAuditLog(somebody, AuditAction.MEMBER_SOCIAL_LINK, origin, detail)).getId(),
                "board-audit-logs", boardLogs.save(new BoardAuditLog(somebody, AuditAction.ARTICLE_CREATE, null, 1L, origin, detail)).getId(),
                "security-logs", securityLogs.save(new SecurityAuditLog(somebody, AuditAction.SOCIAL_LOGIN_SUCCESS, "/login", true, origin, null)).getId());
        refused = securityLogs.save(new SecurityAuditLog(null, AuditAction.LOGIN_FAILURE, "/login", false,
                new AuditOrigin(VISITOR_IP, null), "BAD_CREDENTIALS")).getId();
    }

    /** What an earlier test looked up does not count in the next. */
    @BeforeEach
    void nothingSeenYet() {
        jdbcTemplate.update("DELETE FROM admin_audit_logs WHERE user_id = ?", manager.getUser().getId());
        opened.clear();
    }

    @Test
    void theLogsCarryNoWholeUsernameOrAddress() throws Exception {
        for (var menu : MENUS) {
            for (var who : List.of(READER, MANAGER)) {
                var page = page(menu, "", who);
                assertThat(page).as(menu).contains("lo**************", "203.0.113.*", ">" + rows.get(menu) + "</td>")
                        .doesNotContain(MEMBER, MEMBER_IP);
                var details = send(request("/api/admin/" + menu + "/" + rows.get(menu) + "/details", who, PASSWORD));
                assertThat(details.statusCode()).isEqualTo(200);
                assertThat(details.body()).as(menu).doesNotContain(MEMBER, MEMBER_IP);
            }
        }
        assertThat(send(request("/api/admin/member-audit-logs/" + rows.get("member-audit-logs") + "/details", READER, PASSWORD)).body())
                .contains("username=lo**************, provider=naver");
        assertThat(page("security-logs", "?member=" + member, READER)).contains("placeholder=\"lo**************\"")
                .contains(">" + rows.get("security-logs") + "</td>").doesNotContain(MEMBER, ">" + refused + "</td>");
    }

    @Test
    void aMaskedValueIsFoundOnlyWhole() throws Exception {
        for (var menu : MENUS) {
            var row = ">" + rows.get(menu) + "</td>";
            for (var part : List.of("logmask-some", "mask-somebody", "somebody", "113.77", "203.0.113.7", "0.113", ".77", "03.0.113")) {
                assertThat(page(menu, "?q=" + part, MANAGER)).as(menu + " " + part).doesNotContain(row);
            }
            for (var whole : List.of(MEMBER, MEMBER_IP, "203.0.113", "203.0.113.", "203.0", "203")) {
                assertThat(page(menu, "?q=" + whole, READER)).as(menu + " " + whole).contains(row);
            }
        }
    }

    @Test
    void aMembersNicknameFindsTheirRowsAlsoFromBeforeItChanged() throws Exception {
        members().nickname(MEMBER, "LogMask 옛이름");
        members().nickname(MEMBER, "LogMask 새이름");
        // A nickname that reads as an address does not take over the search for that address.
        members().member("logmask-other", null, VISITOR_IP);
        for (var menu : MENUS) {
            var row = ">" + rows.get(menu) + "</td>";
            assertThat(page(menu, "?q=LogMask%20" + encoded("새이름"), READER)).as(menu).contains(row);
            for (var part : List.of("LogMask", encoded("새이름"), "LogMask%20" + encoded("새이"), "LogMask%20" + encoded("옛이름"))) {
                assertThat(page(menu, "?q=" + part, READER)).as(menu + " " + part).doesNotContain(row);
            }
        }
        assertThat(page("security-logs", "?q=" + VISITOR_IP, READER)).contains(">" + refused + "</td>");
    }

    private static String encoded(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    @Test
    void lookingAtOneRowIsAuditedWithoutTheValues() throws Exception {
        for (var menu : MENUS) {
            var shown = personal(menu, rows.get(menu), MANAGER);
            assertThat(shown.statusCode()).as(shown.body()).isEqualTo(200);
            assertThat(JsonPath.parse(shown.body()).<Map<String, Object>>read("$"))
                    .containsExactlyInAnyOrderEntriesOf(Map.of("username", MEMBER, "ip", MEMBER_IP));
            var log = lastAdminLog();
            assertThat(log.getAction()).isEqualTo("LOG_MEMBER_VIEW");
            assertThat(log.getTargetId()).isEqualTo(String.valueOf(member));
            assertThat(log.getDetail()).endsWith("row=" + menu + ":" + rows.get(menu)).doesNotContain(MEMBER, MEMBER_IP);
            opened.clear(); // Within the hour the same member would not be audited again (RecordPersonalSecurityTest).
        }
        var visitor = personal("security-logs", refused, MANAGER);
        assertThat(JsonPath.parse(visitor.body()).read("$.ip", String.class)).isEqualTo(VISITOR_IP);
        assertThat(lastAdminLog().getAction()).isEqualTo("LOG_ADDRESS_VIEW");
        assertThat(lastAdminLog().getTargetId()).isEqualTo("security-logs:" + refused);
        assertThat(lastAdminLog().getDetail()).doesNotContain(VISITOR_IP);
        assertThat(personal("security-logs", Long.MAX_VALUE, MANAGER).statusCode()).isEqualTo(404);
    }

    @Test
    void anOpenedMemberIsNamedOnEveryLogAndInItsDetails() throws Exception {
        assertThat(personal("security-logs", rows.get("security-logs"), MANAGER).statusCode()).isEqualTo(200);
        for (var menu : MENUS) {
            assertThat(page(menu, "?member=" + member, MANAGER)).as(menu).contains(">" + MEMBER + "</span>", "placeholder=\"" + MEMBER + "\"")
                    .doesNotContain("/" + rows.get(menu) + "/personal");
            assertThat(page(menu, "?member=" + member, READER)).as(menu).doesNotContain(MEMBER, MEMBER_IP);
        }
        var details = "/api/admin/member-audit-logs/" + rows.get("member-audit-logs") + "/details";
        assertThat(send(request(details, MANAGER, PASSWORD)).body()).contains("username=" + MEMBER + ", provider=naver");
        assertThat(send(request(details, READER, PASSWORD)).body()).doesNotContain(MEMBER);
    }

    @Test
    void lookingNeedsTheMenusManageAndTheToken() throws Exception {
        for (var menu : MENUS) {
            var path = "/api/admin/" + menu + "/" + rows.get(menu) + "/personal";
            var reader = personal(menu, rows.get(menu), READER);
            assertThat(reader.statusCode()).as(menu).isEqualTo(403);
            assertThat(reader.body()).doesNotContain(MEMBER_IP);
            assertThat(send(request(path, MANAGER, PASSWORD).POST(HttpRequest.BodyPublishers.noBody())).statusCode())
                    .as("no token").isEqualTo(403);
        }
    }

    @Test
    void itCountsWithTheMembersLookedUp() throws Exception {
        for (int i = 1; i <= 29; i++) {
            adminLogs.save(new AdminAuditLog(manager.getUser(), manager, AuditAction.MEMBER_INFO_VIEW, "-" + i, AuditOrigin.NONE, null));
        }
        assertThat(personal("member-audit-logs", rows.get("member-audit-logs"), MANAGER).statusCode()).as("the 30th").isEqualTo(200);
        assertThat(personal("board-audit-logs", rows.get("board-audit-logs"), MANAGER).statusCode()).as("the same member").isEqualTo(200);
        var refusedNow = personal("security-logs", refused, MANAGER);
        assertThat(refusedNow.statusCode()).isEqualTo(429);
        assertThat(refusedNow.body()).contains("1시간 30명까지").doesNotContain(VISITOR_IP);
    }

    private HttpResponse<String> personal(String menu, Long id, String username) throws Exception {
        return send(withCsrf(request("/api/admin/" + menu + "/" + id + "/personal", username, PASSWORD)
                .POST(HttpRequest.BodyPublishers.noBody()), username, PASSWORD));
    }

    private AdminAuditLog lastAdminLog() {
        return adminLogs.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
    }

    private String page(String menu, String query, String username) throws Exception {
        var page = send(request("/admin/" + menu + query, username, PASSWORD).header("Accept", "text/html"));
        assertThat(page.statusCode()).isEqualTo(200);
        // What the administrator typed comes back in the search box and the links; the rows are what counts.
        var body = page.body();
        return query.startsWith("?q=") ? body.substring(body.indexOf("id=\"audit-logs\"")) : body;
    }

    private AdminUser admin(String username) {
        return admins.save(new AdminUser(users.save(new User(username, encoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    private void allow(AdminUser admin, AclPermission permission) {
        for (var menu : MENUS) {
            aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu, permission, AclSubjectType.ADMIN,
                    String.valueOf(admin.getId())));
        }
    }
}
