package com.javaboard.controller.admin.presence;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.mcp.McpClient;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.mcp.McpActiveCallers;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.presence.LiveVisitors;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The administrators' 현재 접속자 list and its dashboard card: members, guests, robots and AI apps, from a browser or the
 * member app, each with the kind of screen they are on; never the address of a page, and a whole nickname or IP address
 * only of a row opened with "개인정보 보기", which the audit log keeps.
 * Usernames start with "cvl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CurrentVisitorListTest extends WebIntegrationTest {

    private static final String PASSWORD = "Visitors!pass1";
    private static final String CHROME =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Safari/537.36";
    private static final String GOOGLEBOT = "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)";
    private static final String APP = "Dart/3.10 (dart:io)";
    private static final Pattern ROW = Pattern.compile("<tr class=\"visitor-row.*?</tr>", Pattern.DOTALL);

    @Autowired
    private LiveVisitors liveVisitors;

    @Autowired
    private McpActiveCallers mcpCallers;

    @Autowired
    private McpClientRepository mcpClients;

    @Autowired
    private CurrentVisitors currentVisitors;

    @Autowired
    private OpenedPersonal opened;

    @Autowired
    private AdminAuditLogRepository adminLogs;

    @Autowired
    private AclPolicyRepository aclPolicies;

    private HttpClient admin;

    @BeforeAll
    void seed() throws Exception {
        members().member("cvl-member", PASSWORD, "접속목록회원");
        grantAllAdminMenus(members().admin("cvl-admin", PASSWORD, AdminRole.ADMIN));
        members().admin("cvl-limited", PASSWORD, AdminRole.ADMIN);
        grantAllAdminMenus(members().admin("cvl-other", PASSWORD, AdminRole.ADMIN));
        var reader = members().admin("cvl-reader", PASSWORD, AdminRole.ADMIN);
        aclPolicies.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, "current-visitors", AclPermission.READ,
                AclSubjectType.ADMIN, String.valueOf(reader.getId())));
        admin = browser();
        login(admin, "cvl-admin", PASSWORD);
    }

    @BeforeEach
    void nobody() {
        opened.clear();
        seen().clear();
        ((Map<?, ?>) ReflectionTestUtils.getField(mcpCallers, "lastCalls")).clear();
    }

    @SuppressWarnings("unchecked")
    private Map<Object, LiveVisitors.Visitor> seen() {
        return (Map<Object, LiveVisitors.Visitor>) ReflectionTestUtils.getField(liveVisitors, "seen");
    }

    private void visit(HttpClient client, String path, String userAgent) throws Exception {
        assertThat(client.send(htmlRequest(path).setHeader(HttpHeaders.USER_AGENT, userAgent).GET().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).as(path).isEqualTo(200);
    }

    /** A robot from another machine; one from this machine is the site opening its own pages. */
    private void robot(String pattern, String userAgent) {
        var request = new org.springframework.mock.web.MockHttpServletRequest("GET", "/");
        request.setRemoteAddr("203.0.113.8");
        request.addHeader("User-Agent", userAgent);
        request.setAttribute(org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, pattern);
        liveVisitors.visit(request, null);
    }

    private void app(String path, String token, String platform) throws Exception {
        var request = request(path).setHeader(HttpHeaders.USER_AGENT, APP);
        if (platform != null) {
            request.header("X-App-Platform", platform);
        }
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        assertThat(send(request.GET()).statusCode()).as(path).isEqualTo(200);
    }

    private String list(String query) throws Exception {
        var page = get(admin, "/admin/current-visitors" + query);
        assertThat(page.statusCode()).isEqualTo(200);
        return page.body();
    }

    /** The text of each row. */
    private static List<String> rows(String page) {
        return ROW.matcher(page).results()
                .map(row -> row.group().replaceAll("(?s)<button.*?</button>|<div class=\"address-check\".*?</div>", " ")
                        .replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").strip()).toList();
    }

    @Test
    void membersGuestsAndRobotsShowWithTheirScreenOnly() throws Exception {
        var member = browser();
        loginMember(member, "cvl-member", PASSWORD);
        nobody(); // the sign-in page counted the browser as a guest
        robot("/search", GOOGLEBOT);
        visit(browser(), "/search?q=" + "secretword", CHROME);
        visit(member, "/my/profile", CHROME);

        var page = list("");
        assertThat(rows(page)).containsExactly("회원 접***** 마이페이지 Chrome, Windows",
                "비회원 127.0.0.* 검색 Chrome, Windows", "봇 203.0.113.* 검색 Googlebot");
        assertThat(seen().values()).filteredOn(visitor -> visitor.userId() != null)
                .as("a member's address is not shown, so not kept").singleElement()
                .satisfies(visitor -> assertThat(visitor.ipAddress()).isNull());
        assertThat(page).doesNotContain("접속목록회원", "cvl-member", "127.0.0.1", "secretword", "/my/profile\"",
                "href=\"https://www.abuseipdb.com");
        assertThat(rows(list("?kind=robot"))).containsExactly("봇 203.0.113.* 검색 Googlebot");
        assertThat(rows(list("?kind=mcp"))).isEmpty();
        assertThat(list("?kind=mcp")).contains("지금 접속 중인 사람이 없습니다.");
        assertThat(rows(list("?kind=nonsense"))).hasSize(3);
    }

    /** The row's id: what its "개인정보 보기" asks for. */
    private static long id(String page) {
        var button = Pattern.compile("data-personal-url=\"/api/admin/current-visitors/(\\d+)/personal\"").matcher(page);
        assertThat(button.find()).as("개인정보 보기").isTrue();
        return Long.parseLong(button.group(1));
    }

    private HttpResponse<String> personal(long id, String username) throws Exception {
        return send(withCsrf(request("/api/admin/current-visitors/" + id + "/personal", username, PASSWORD)
                .POST(HttpRequest.BodyPublishers.noBody()), username, PASSWORD));
    }

    @Test
    void openingARowIsAuditedAndThenItsAddressCanBeLookedUp() throws Exception {
        robot("/search", GOOGLEBOT);
        long id = id(list("?kind=robot"));
        robot("/", GOOGLEBOT);
        assertThat(id(list("?kind=robot"))).as("the same while they stay").isEqualTo(id);

        long before = adminLogs.count();
        var shown = personal(id, "cvl-admin");
        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).isEqualTo("{\"ip\":\"203.0.113.8\"}");
        var log = adminLogs.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
        assertThat(log.getAction()).isEqualTo(AuditAction.LOG_ADDRESS_VIEW.name());
        assertThat(log.getTargetId()).isEqualTo("current-visitors:" + id);
        assertThat(String.valueOf(log.getDetail())).doesNotContain("203.0.113.8");
        assertThat(adminLogs.count()).isEqualTo(before + 1);

        assertThat(list("?kind=robot")).contains(">203.0.113.8</span>", "href=\"https://www.abuseipdb.com/check/203.0.113.8\"")
                .doesNotContain("reveal-personal");
        var other = browser();
        login(other, "cvl-other", PASSWORD);
        assertThat(get(other, "/admin/current-visitors?kind=robot").body()).as("another administrator")
                .contains("203.0.113.*", "reveal-personal").doesNotContain("203.0.113.8");

        nobody();
        assertThat(personal(id, "cvl-admin").statusCode()).as("who left").isEqualTo(404);
    }

    @Test
    void aMembersRowOpensTheNicknameAndAnAiAppsTheAddress() throws Exception {
        mcpCallers.called(members().id("cvl-member"), "198.51.100.23", null, "claude-ai");
        long member = id(list(""));
        mcpCallers.called(members().id("cvl-member"), "198.51.100.23", null, "claude-ai");
        assertThat(personal(member, "cvl-admin").body()).isEqualTo("{\"nickname\":\"접속목록회원\"}");
        var log = adminLogs.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
        assertThat(log.getAction()).isEqualTo(AuditAction.LOG_MEMBER_VIEW.name());
        assertThat(log.getTargetId()).isEqualTo(String.valueOf(members().id("cvl-member")));
        assertThat(log.getDetail()).endsWith("row=current-visitors:" + member);
        assertThat(list("?kind=mcp")).contains(">접속목록회원</span>").doesNotContain("reveal-personal");

        nobody();
        mcpCallers.called(null, "198.51.100.23", null, "");
        assertThat(personal(id(list("")), "cvl-admin").body()).isEqualTo("{\"ip\":\"198.51.100.23\"}");
    }

    @Test
    void anAdministratorWhoOnlyReadsTheMenuCannotOpenARow() throws Exception {
        robot("/", GOOGLEBOT);
        var refused = personal(id(list("")), "cvl-reader");
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).doesNotContain("203.0.113.8");
    }

    @Test
    void theAppsMembersAndGuestsShowWithTheirPhone() throws Exception {
        var token = appToken("cvl-member", PASSWORD);
        nobody();
        app("/api/v1/home", null, "android");
        app("/api/v1/home", null, "ios");
        app("/api/v1/home", null, null); // not the app
        app("/api/v1/messages", token, "ios");
        app("/api/v1/notifications/unread-count", token, "ios"); // opens no screen: still in the messages

        assertThat(rows(list(""))).containsExactly("회원 접***** 쪽지함 아이폰 앱",
                "비회원 127.0.0.* 첫 화면 아이폰 앱", "비회원 127.0.0.* 첫 화면 안드로이드 앱");
    }

    @Test
    void theAppCountsInTheSiteCountToo() throws Exception {
        var token = appToken("cvl-member", PASSWORD);
        jdbcTemplate.update("DELETE FROM current_visitors");
        ((Map<?, ?>) ReflectionTestUtils.getField(currentVisitors, "written")).clear();
        app("/api/v1/home", null, "android");
        app("/api/v1/home", null, "ios");
        app("/api/v1/home", token, "ios");
        app("/api/v1/messages", token, "ios");
        app("/api/v1/home", null, null);
        assertThat(jdbcTemplate.queryForList("SELECT visitor_key FROM current_visitors", String.class)).hasSize(3);
    }

    @Test
    void theSiteOpeningItsOwnPagesIsNobody() throws Exception {
        visit(browser(), "/", "javaboard-warm-up-bot");
        visit(browser(), "/", "curl/8.18.0");
        assertThat(rows(list(""))).isEmpty();
        robot("/", "some-other-bot/1.0");
        // A person using the server's own computer still shows.
        visit(browser(), "/", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:146.0) Gecko/20100101 Firefox/146.0");
        assertThat(rows(list(""))).containsExactly("비회원 127.0.0.* 첫 화면 Firefox, Windows",
                "봇 203.0.113.* 첫 화면 some-other-bot");
    }

    @Test
    void aiAppsShowAsMcpWithTheAppsName() throws Exception {
        var app = mcpClients.save(new McpClient("cvl-client", "Claude", List.of("https://example.com/cb"), "192.0.2.1"));
        mcpCallers.called(null, "198.51.100.23", null, "");
        mcpCallers.called(members().id("cvl-member"), null, app.getId(), "claude-ai");
        assertThat(rows(list("?kind=mcp"))).containsExactlyInAnyOrder("MCP 접***** AI 앱으로 글 읽기 Claude",
                "MCP 198.51.100.* AI 앱으로 글 읽기 알 수 없음");
    }

    @Test
    void theCardAndTheListCountTheSameAndForgetWhoLeft() throws Exception {
        visit(browser(), "/", CHROME);
        robot("/", GOOGLEBOT);
        mcpCallers.called(null, "198.51.100.23", null, "");
        seen().put("gone", new LiveVisitors.Visitor(7, null, false, "첫 화면", "Chrome, Windows", "192.0.2.9",
                Instant.now().minus(Duration.ofMinutes(6))));

        assertThat(rows(list(""))).hasSize(3);
        var dashboard = get(admin, "/admin/dashboard").body();
        assertThat(dashboard).contains("id=\"stat-online-list\" href=\"/admin/current-visitors\"",
                "class=\"stat-value\">3<");
        for (var count : Map.of("member", 0, "guest", 1, "robot", 1, "mcp", 1).entrySet()) {
            assertThat(dashboard).containsPattern("id=\"stat-online-" + count.getKey() + "\"[^>]*>" + count.getValue() + "<");
        }

        assertThat(seen()).containsKey("gone");
        liveVisitors.forgetOld();
        assertThat(seen()).doesNotContainKey("gone").hasSize(2);
    }

    @Test
    void anAdministratorWithoutTheMenuSeesTheNumbersOnly() throws Exception {
        var limited = browser();
        login(limited, "cvl-limited", PASSWORD);
        assertThat(get(limited, "/admin/current-visitors").statusCode()).isEqualTo(403);
        assertThat(get(limited, "/admin/dashboard").body()).contains("id=\"stat-online\"")
                .doesNotContain("href=\"/admin/current-visitors\"", "id=\"visit-chart\"", "id=\"stat-mcp\"", "id=\"recent-logs\"",
                        "id=\"stat-sign-ins\"");
    }
}
