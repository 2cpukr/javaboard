package com.javaboard.controller.admin.audit;

import com.javaboard.domain.app.AppSession;
import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.domain.attacklog.AttackKind;
import com.javaboard.domain.attacklog.AttackLog;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.domain.errorlog.ServerError;
import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.domain.mcp.McpClient;
import com.javaboard.domain.mcp.McpUsage;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.domain.point.PointReason;
import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Security: every record screen that names members or addresses (points, mail requests, throttling, errors, downloads,
 * MCP) sends them masked, in the text and behind it, and gives one row's only to who manages the menu, with
 * an audit log. Usernames start with "recmask-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RecordPersonalSecurityTest extends WebIntegrationTest {

    private static final String PASSWORD = "RecMask!pass1";
    private static final String READER = "recmask-reader";
    private static final String MANAGER = "recmask-manager";
    private static final String MEMBER = "recmask-somebody";
    private static final String NICKNAME = "가림시험회원";
    private static final String OTHER_NICKNAME = "선물받은이웃";
    private static final String IP = "203.0.113.88";
    private static final Map<String, Object> NAMED = Map.of("nickname", NICKNAME);
    private static final Map<String, Object> NAMED_FROM = Map.of("nickname", NICKNAME, "ip", IP);
    private static final Map<String, Object> FROM = Map.of("ip", IP);
    private static final List<String> MENUS = List.of("points", "mail-requests", "rate-limits", "error-logs", "attack-logs",
            "attachment-downloads", "mcp");

    /** One masked row: the screen, where "개인정보 보기" asks, what it answers and what the audit log says of the row. */
    private record Case(String page, String personal, Map<String, Object> values, String row) {
    }

    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transaction;
    @Autowired private PasswordEncoder encoder;
    @Autowired private AdminAuditLogRepository adminLogs;
    @Autowired private OpenedPersonal opened;

    private Long member;
    private List<Case> cases;

    @BeforeAll
    void seed() {
        transaction.executeWithoutResult(status -> {
            admin(READER, List.of(AclPermission.READ));
            admin(MANAGER, List.of(AclPermission.READ, AclPermission.MANAGE));
            var somebody = save(new User(MEMBER, "x"));
            save(new UserProfile(somebody, NICKNAME));
            member = somebody.getId();
            var month = LocalDate.of(2019, 3, 1);
            var file = Mockito.mock(ArticleAttachment.class);
            Mockito.when(file.getId()).thenReturn(987_001L);
            Mockito.when(file.getArticleId()).thenReturn(987_002L);
            Mockito.when(file.getOriginalName()).thenReturn("recmask.pdf");

            var points = save(new PointHistory(somebody, PointEntryType.USE, -5, 0, 0, "포인트 선물 → " + OTHER_NICKNAME
                    + " (수수료 1점)", PointReason.GIFT_SEND, "1", null, null)).getId();
            var mail = save(new MailRequest(MailRequestKind.PASSWORD_RESET, MailRequestResult.SENT, member, "x", IP)).getId();
            var strangerMail = save(new MailRequest(MailRequestKind.PASSWORD_RESET, MailRequestResult.NO_MEMBER, null, "x", IP)).getId();
            var limit = save(new RateLimitLog(RateLimitArea.APP, IP, member, Duration.ZERO, AgentKind.PROGRAM, "curl", null, null)).getId();
            var error = save(new ServerError(500, "GET", "/recmask", "java.lang.IllegalStateException", "m", null, member, IP, "agent")).getId();
            var notFound = save(new NotFoundLog(IP, month, 404, false, 3, "/recmask", "agent", Instant.now(), Instant.now())).getId();
            var attack = save(new AttackLog(IP, month, AttackKind.SQL, 3, "/recmask", "agent", Instant.now(), Instant.now())).getId();
            var download = save(new AttachmentDownload(file, 987_003L, AccessType.DOWNLOAD, member, IP, "agent")).getId();
            var strangerDownload = save(new AttachmentDownload(file, 987_003L, AccessType.DOWNLOAD, null, IP, "agent")).getId();
            var client = save(new McpClient("recmask-client", "가림 앱", List.of("https://example.test/callback"), IP)).getId();
            var signIn = new AppSession(member, "x", "가림 앱", client, false, IP, "agent");
            var later = Instant.now().plusSeconds(3600);
            signIn.renew("recmask-access", later, "recmask-refresh", "recmask-family", later, IP, "agent");
            var connection = save(signIn).getId();
            var calls = save(new McpUsage(month, member, null, 0L, 7)).getId();
            var strangerCalls = save(new McpUsage(month, null, IP, 0L, 7)).getId();
            var username = Map.<String, Object>of("username", MEMBER, "ip", IP);

            cases = List.of(
                    new Case("points", "points/" + points, NAMED, "points:" + points),
                    new Case("mail-requests?result=all", "mail-requests/" + mail, username, "mail-requests:" + mail),
                    new Case("mail-requests?result=all", "mail-requests/" + strangerMail, FROM, "mail-requests:" + strangerMail),
                    new Case("rate-limits", "rate-limits/" + limit, NAMED_FROM, "rate-limits:" + limit),
                    new Case("error-logs", "error-logs/" + error, NAMED_FROM, "error-logs:" + error),
                    new Case("error-logs?view=not-found&from=" + month + "&to=" + month + "", "error-logs/not-found/" + notFound, FROM, "not-found:" + notFound),
                    new Case("attack-logs?from=" + month + "&to=" + month, "attack-logs/" + attack, FROM, "attack-logs:" + attack),
                    new Case("attachment-downloads", "attachment-downloads/" + download, NAMED_FROM, "attachment-downloads:" + download),
                    new Case("attachment-downloads", "attachment-downloads/" + strangerDownload, FROM, "attachment-downloads:" + strangerDownload),
                    new Case("mcp", "mcp/connections/" + connection, NAMED, "mcp-connections:" + connection),
                    new Case("mcp?month=2019-03", "mcp/calls/" + calls, NAMED, "mcp:" + calls),
                    new Case("mcp?month=2019-03", "mcp/calls/" + strangerCalls, FROM, "mcp:" + strangerCalls));
        });
    }

    /** The MCP screen lists the members' connections only while members may connect. */
    @BeforeEach
    void membersMayConnect() {
        siteSettings().set("mcp.member_enabled", "true");
        opened.clear();
    }

    @Test
    void theScreensCarryNoWholeNameOrAddress() throws Exception {
        for (var each : cases) {
            for (var who : List.of(READER, MANAGER)) {
                var page = send(request("/admin/" + each.page(), who, PASSWORD).header("Accept", "text/html"));
                assertThat(page.statusCode()).as(each.page()).isEqualTo(200);
                assertThat(page.body()).as(each.page()).containsOnlyOnce("/api/admin/" + each.personal() + "/personal")
                        .contains("class=\"personal-info-note").doesNotContain(NICKNAME, OTHER_NICKNAME, MEMBER, IP)
                        .doesNotContain("href=\"https://www.abuseipdb.com");
            }
        }
        assertThat(send(request("/admin/points?memberId=" + member, READER, PASSWORD).header("Accept", "text/html")).body())
                .contains("포인트 선물 → 선***** (수수료 1점)").doesNotContain(MEMBER, NICKNAME, OTHER_NICKNAME);
    }

    @Test
    void lookingAtOneRowIsAuditedWithoutTheValues() throws Exception {
        for (var each : cases) {
            opened.clear();
            var shown = personal(each, MANAGER);
            assertThat(shown.statusCode()).as(each.personal() + " " + shown.body()).isEqualTo(200);
            assertThat(JsonPath.parse(shown.body()).<Map<String, Object>>read("$")).as(each.personal())
                    .containsExactlyInAnyOrderEntriesOf(each.values());
            var log = adminLogs.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
            boolean named = each.values().size() > 1 || !each.values().containsKey("ip");
            assertThat(log.getAction()).as(each.personal()).isEqualTo((named ? AuditAction.LOG_MEMBER_VIEW : AuditAction.LOG_ADDRESS_VIEW).name());
            assertThat(log.getTargetId()).isEqualTo(named ? String.valueOf(member) : each.row());
            assertThat(String.valueOf(log.getDetail())).doesNotContain(NICKNAME, MEMBER, IP);
            if (named) {
                assertThat(log.getDetail()).endsWith("row=" + each.row());
            }
        }
    }

    /** For an hour, on every screen, only for the one who opened it, with one audit row and one of the limit's views. */
    @Test
    void anOpenedAddressStaysOpenForWhoOpenedIt() throws Exception {
        var from = cases.stream().filter(each -> each.values().equals(FROM)).toList();
        var before = adminLogs.count();
        for (var each : from) {
            assertThat(personal(each, MANAGER).body()).contains(IP);
            assertThat(personal(each, MANAGER).body()).contains(IP);
        }
        assertThat(adminLogs.count()).as("one look at one address").isEqualTo(before + 1);
        for (var each : cases.stream().filter(shown -> shown.values().containsKey("ip")).toList()) {
            var opener = send(request("/admin/" + each.page(), MANAGER, PASSWORD).header("Accept", "text/html")).body();
            assertThat(opener).as(each.page()).contains(">" + IP + "</a>").doesNotContain(NICKNAME, MEMBER);
            assertThat(opener.contains("/" + each.personal() + "/personal")).as("only a masked name still needs the button: " + each.personal())
                    .isEqualTo(each.values().size() > 1);
            assertThat(send(request("/admin/" + each.page(), READER, PASSWORD).header("Accept", "text/html")).body())
                    .as(each.page()).doesNotContain(IP);
        }

        // Where an administrator decides what to block, it can now be looked up; the other site is not told from where.
        for (var screen : List.of("rate-limits", "attack-logs?from=2019-03-01&to=2019-03-01",
                "error-logs?view=not-found&from=2019-03-01&to=2019-03-01",
                "ip-activity/" + from.stream().filter(each -> each.row().startsWith("attack-logs:")).findFirst().orElseThrow().row().replace(':', '/'))) {
            assertThat(send(request("/admin/" + screen, MANAGER, PASSWORD).header("Accept", "text/html")).body()).as(screen)
                    .containsPattern("<a target=\"_blank\" rel=\"noopener noreferrer\"[^>]* href=\"https://www\\.abuseipdb\\.com/check/"
                            + java.util.regex.Pattern.quote(IP) + "\"");
        }

        // Its member is not open yet, so that is one more look; the same row again is not.
        var named = cases.stream().filter(each -> each.values().equals(NAMED_FROM)).findFirst().orElseThrow();
        assertThat(personal(named, MANAGER).body()).contains(NICKNAME);
        assertThat(personal(named, MANAGER).body()).contains(NICKNAME);
        assertThat(adminLogs.count()).isEqualTo(before + 2);
    }

    /** For an hour, on every screen and row, only for the one who opened it; an address not opened stays masked. */
    @Test
    void anOpenedMemberStaysOpenForWhoOpenedThem() throws Exception {
        var named = cases.stream().filter(each -> !each.values().equals(FROM)).toList();
        var points = named.stream().filter(each -> each.values().equals(NAMED)).findFirst().orElseThrow();
        for (var each : named) {
            opened.clear();
            var before = adminLogs.count();
            assertThat(personal(points, MANAGER).body()).contains(NICKNAME);
            var opener = send(request("/admin/" + each.page(), MANAGER, PASSWORD).header("Accept", "text/html")).body();
            var name = each.values().containsKey("username") ? MEMBER : NICKNAME;
            assertThat(opener).as(each.page()).contains(">" + name + "</span>").doesNotContain(IP, OTHER_NICKNAME);
            assertThat(opener.contains("/" + each.personal() + "/personal")).as("only a masked address still needs the button: " + each.personal())
                    .isEqualTo(each.values().containsKey("ip"));
            assertThat(send(request("/admin/" + each.page(), READER, PASSWORD).header("Accept", "text/html")).body())
                    .as(each.page()).doesNotContain(NICKNAME, MEMBER);
            assertThat(adminLogs.count()).as("seeing them again is not one more look").isEqualTo(before + 1);
        }
    }

    @Test
    void lookingAndBlockingNeedTheMenusManage() throws Exception {
        for (var each : cases) {
            var refused = personal(each, READER);
            assertThat(refused.statusCode()).as(each.personal()).isEqualTo(403);
            assertThat(refused.body()).doesNotContain(NICKNAME, IP);
        }
        var row = cases.stream().filter(each -> each.row().startsWith("not-found:")).findFirst().orElseThrow().row();
        var block = sendJson("POST", "/api/admin/ip-blocks/recorded", MANAGER, PASSWORD,
                "{\"menu\":\"error-logs\",\"id\":" + row.substring("not-found:".length()) + "}");
        assertThat(block.statusCode()).as("the IP block menu's MANAGE, which this administrator does not have").isEqualTo(403);
    }

    private HttpResponse<String> personal(Case each, String username) throws Exception {
        return send(withCsrf(request("/api/admin/" + each.personal() + "/personal", username, PASSWORD)
                .POST(HttpRequest.BodyPublishers.noBody()), username, PASSWORD));
    }

    private <T> T save(T entity) {
        entityManager.persist(entity);
        return entity;
    }

    private void admin(String username, List<AclPermission> permissions) {
        var admin = save(new AdminUser(save(new User(username, encoder.encode(PASSWORD))), AdminRole.ADMIN));
        entityManager.flush();
        MENUS.stream().flatMap(menu -> permissions.stream().map(permission -> AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE,
                menu, permission, AclSubjectType.ADMIN, String.valueOf(admin.getId())))).forEach(this::save);
    }
}
