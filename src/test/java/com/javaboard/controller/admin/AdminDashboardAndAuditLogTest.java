package com.javaboard.controller.admin;

import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.AuditOrigin;
import com.javaboard.domain.audit.BoardAuditLog;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import org.springframework.beans.factory.annotation.Autowired;
import com.javaboard.repository.audit.MemberAuditLogRepository;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.ServiceTimeZone;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.javaboard.support.TextOrder.inOrder;
import static com.javaboard.support.TestHtml.unversioned;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The dashboard, the audit log pages (one per audit table), the shared admin layout and signing out. */
class AdminDashboardAndAuditLogTest extends AdminWebTestSupport {

    /** A board id no test class sharing this database creates, so the log shows "게시판 #id" instead of a board's name. */
    private static final long NO_SUCH_BOARD = 990_003L;

    private AdminAuditLog adminLog(String targetId, String ip) {
        return auditRepository.save(new AdminAuditLog(admin.getUser(), admin, AuditAction.SITE_SETTING_UPDATE, targetId,
                new AuditOrigin(ip, "test-agent"), "username=test-admin"));
    }

    private SecurityAuditLog securityLog(AuditAction action, String path, boolean success, String ip, String detail) {
        return securityLogRepository.save(new SecurityAuditLog(null, action, path, success, new AuditOrigin(ip, null), detail));
    }

    private SecurityAuditLog refused(String ip) {
        return securityLog(AuditAction.ACCESS_DENIED, "/admin/**", false, ip, "INSUFFICIENT_PRIVILEGE");
    }

    @Test
    void adminLayoutHighlightsTheCurrentMenuAndShowsTheSignedInUser() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");

            Map<String, String> pages = Map.of(PAGE, "/admin/settings", "/admin/dashboard", "/admin/dashboard",
                    "/admin/audit-logs", "/admin/audit-logs", "/admin/member-audit-logs", "/admin/member-audit-logs",
                    "/admin/board-audit-logs", "/admin/board-audit-logs", "/admin/security-logs", "/admin/security-logs");
            for (var entry : pages.entrySet()) {
                var page = client.send(htmlRequest(entry.getKey()).build(), HttpResponse.BodyHandlers.ofString());
                assertThat(page.statusCode()).isEqualTo(200);
                assertThat(unversioned(page.body())).contains("/admin/common-ui/admin.css", "javaboard</span> <span class=\"text-indigo-600\">Admin</span>",
                        ">test-admin</span>",
                        "href=\"/admin/dashboard\"", "href=\"/admin/settings\"", "href=\"/admin/audit-logs\"");
                var links = Pattern.compile("<a href=\"(/admin/[^\"]+)\"([^>]*)>").matcher(page.body());
                var highlighted = new java.util.ArrayList<String>();
                while (links.find()) {
                    if (Pattern.compile("class=\"[^\"]*\\bactive\\b").matcher(links.group(2)).find()) {
                        assertThat(links.group(2)).contains("aria-current=\"page\"");
                        highlighted.add(links.group(1));
                    }
                }
                assertThat(highlighted).containsExactly(entry.getValue());
            }
        }
    }

    @Test
    void logoutFormSendsCsrfTokenAndEndsTheSession() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var page = client.send(htmlRequest(PAGE).build(), HttpResponse.BodyHandlers.ofString());
            var form = Pattern.compile("<form class=\"logout\" method=\"post\" action=\"/admin/logout\">\\s*"
                    + "<input type=\"hidden\" name=\"_csrf\" value=\"([^\"]+)\"").matcher(page.body());
            assertThat(form.find()).isTrue();

            var logout = client.send(htmlRequest("/admin/logout")
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(
                            "_csrf=" + URLEncoder.encode(form.group(1), StandardCharsets.UTF_8)))
                    .build(), HttpResponse.BodyHandlers.ofString());
            assertThat(logout.statusCode()).isEqualTo(302);
            assertThat(logout.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                    assertThat(value).endsWith("/admin/login?logout"));

            var afterLogout = client.send(htmlRequest(PAGE).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(afterLogout.statusCode()).isEqualTo(302);
            assertThat(afterLogout.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                    assertThat(value).endsWith("/admin/login"));
        }
    }

    @Test
    void eachAuditLogPageListsItsOwnTableNewestFirstWithBadgesAndFormattedTime() throws Exception {
        var change = adminLog("site.audit-view", "10.0.0.1");
        var failure = securityLog(AuditAction.LOGIN_FAILURE, "/login", false, "10.0.0.2", "BAD_CREDENTIALS");
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(serviceTimeZone.zone());

            // Administrators' changes: the endpoint under the action, no outcome column, no security events.
            var admins = client.send(htmlRequest("/admin/audit-logs").build(), HttpResponse.BodyHandlers.ofString()).body();
            assertThat(admins).contains("<title>관리자 감사 로그 | Javaboard</title>", "작업 구분", "전체 " + auditRepository.count() + "건")
                    .satisfies(inOrder(">" + change.getId() + "</td>", ">test-admin</span>", "bg-indigo-50",
                            ">SITE_SETTING_UPDATE</span>", ">/api/admin/settings</div>", ">10.0.0.1</span>",
                            ">" + format.format(change.getCreatedAt()) + "</td>"))
                    .doesNotContain("성공 여부", ">LOGIN_FAILURE</span>", "10.0.0.2", "username=test-admin");

            // Security events: no account on a failure, its reason, and the outcome.
            var security = client.send(htmlRequest("/admin/security-logs").build(), HttpResponse.BodyHandlers.ofString()).body();
            assertThat(security).contains("<title>보안 로그 | Javaboard</title>", "성공 여부",
                            "전체 " + securityLogRepository.count() + "건")
                    .satisfies(inOrder(">" + failure.getId() + "</td>", "text-slate-400", "—", "bg-amber-50",
                            ">LOGIN_FAILURE</span>", ">/login</div>", ">10.0.0.*</span>", "bg-red-100", ">실패</span>",
                            ">BAD_CREDENTIALS</div>", ">" + format.format(failure.getCreatedAt()) + "</td>"))
                    .doesNotContain(">SITE_SETTING_UPDATE</span>", "10.0.0.1", "10.0.0.2");
        } finally {
            auditRepository.delete(change);
            securityLogRepository.delete(failure);
        }
    }

    @Autowired
    private MemberAuditLogRepository memberLogRepository;

    @Autowired
    private BoardAuditLogRepository boardLogRepository;

    @Test
    void membersAccountActionsAndBoardWritingHaveTheirOwnPages() throws Exception {
        var origin = new AuditOrigin("10.0.5.1", null);
        var signup = memberLogRepository.save(new MemberAuditLog(admin.getUser(), AuditAction.MEMBER_REGISTER, origin, null));
        var post = boardLogRepository.save(new BoardAuditLog(admin.getUser(), AuditAction.ARTICLE_CREATE, NO_SUCH_BOARD, 41L, origin, null));
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var members = client.send(htmlRequest("/admin/member-audit-logs").build(), HttpResponse.BodyHandlers.ofString()).body();
            assertThat(members).contains("<title>회원 감사 로그 | Javaboard</title>")
                    .satisfies(inOrder(">" + signup.getId() + "</td>", ">MEMBER_REGISTER</span>", ">10.0.5.*</span>"))
                    .doesNotContain(">ARTICLE_CREATE</span>", "성공 여부");
            var boards = client.send(htmlRequest("/admin/board-audit-logs").build(), HttpResponse.BodyHandlers.ofString()).body();
            assertThat(boards).contains("<title>게시판 감사 로그 | Javaboard</title>")
                    .satisfies(inOrder(">" + post.getId() + "</td>", ">ARTICLE_CREATE</span>", ">게시판 #" + NO_SUCH_BOARD + " · ARTICLE #41</div>"))
                    .doesNotContain(">MEMBER_REGISTER</span>", "성공 여부");
        } finally {
            memberLogRepository.delete(signup);
            boardLogRepository.delete(post);
        }
    }

    @Test
    void auditLogsAreNarrowedByWordsDaysAndOnTheSecurityLogByOutcome() throws Exception {
        var failure = securityLog(AuditAction.LOGIN_FAILURE, "/login", false, "10.9.1.1", "BAD_CREDENTIALS");
        var success = securityLog(AuditAction.LOGIN_SUCCESS, "/login", true, "10.9.1.2", null);
        var other = securityLog(AuditAction.LOGIN_FAILURE, "/login", false, "10.9.2.3", "BAD_CREDENTIALS");
        var change = adminLog("site.filter-test", "10.9.3.4");
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var byIp = client.send(htmlRequest("/admin/security-logs?q=10.9.1").build(), HttpResponse.BodyHandlers.ofString()).body();
            assertThat(byIp).contains(">" + failure.getId() + "</td>", ">" + success.getId() + "</td>", "찾은 기록 2건")
                    .doesNotContain(">" + other.getId() + "</td>");
            var failures = client.send(htmlRequest("/admin/security-logs?q=10.9.1&outcome=failure").build(),
                    HttpResponse.BodyHandlers.ofString()).body();
            assertThat(failures).contains(">" + failure.getId() + "</td>", "<option value=\"failure\" selected=\"selected\">")
                    .doesNotContain(">" + success.getId() + "</td>");
            var today = java.time.LocalDate.now(serviceTimeZone.zone());
            var past = client.send(htmlRequest("/admin/security-logs?q=10.9.1&to=" + today.minusDays(3)).build(),
                    HttpResponse.BodyHandlers.ofString()).body();
            assertThat(past).contains("조건에 맞는 기록이 없습니다.");
            var admins = client.send(htmlRequest("/admin/audit-logs?q=10.9.3&from=" + today + "&to=" + today).build(),
                    HttpResponse.BodyHandlers.ofString()).body();
            assertThat(admins).contains(">" + change.getId() + "</td>", "찾은 기록 1건").doesNotContain("name=\"outcome\"");

            // A click on an action badge keeps the other conditions and shows only that action.
            assertThat(byIp).contains("href=\"/admin/security-logs?q=10.9.1&amp;action=LOGIN_FAILURE\" class=\"action-filter\"",
                    "<option value=\"LOGIN_FAILURE\">LOGIN_FAILURE</option>").doesNotContain("<option value=\"SITE_SETTING_UPDATE\"");
            var oneAction = client.send(htmlRequest("/admin/security-logs?q=10.9&action=LOGIN_FAILURE").build(),
                    HttpResponse.BodyHandlers.ofString()).body();
            assertThat(oneAction).contains(">" + failure.getId() + "</td>", ">" + other.getId() + "</td>", "찾은 기록 2건",
                    "<option value=\"LOGIN_FAILURE\" selected=\"selected\">").doesNotContain(">" + success.getId() + "</td>");
            // The last hours (the dashboard cards): a row moved two days back drops out.
            jdbcTemplate.update("UPDATE security_audit_logs SET created_at = ? WHERE id = ?",
                    java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(2))), other.getId());
            var recent = client.send(htmlRequest("/admin/security-logs?q=10.9&outcome=failure&hours=24").build(),
                    HttpResponse.BodyHandlers.ofString()).body();
            assertThat(recent).contains(">" + failure.getId() + "</td>", "찾은 기록 1건", "최근 24시간",
                    "<input type=\"hidden\" name=\"hours\" value=\"24\">").doesNotContain(">" + other.getId() + "</td>");
        } finally {
            securityLogRepository.deleteAll(java.util.List.of(failure, success, other));
            auditRepository.delete(change);
        }
    }

    @Test
    void auditTimesFollowTheServiceTimeZoneSettingNotTheServerZone() throws Exception {
        var original = repository.findById(ServiceTimeZone.KEY).map(SiteSetting::getSettingValue).orElse(null);
        var log = securityLog(AuditAction.LOGIN_FAILURE, "/login", false, "10.0.0.3", "BAD_CREDENTIALS");
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            // A zone other than the server's, so the check cannot pass by accident.
            var zone = ZoneId.systemDefault().getId().equals("Pacific/Kiritimati") ? "America/Adak" : "Pacific/Kiritimati";
            var saved = client.send(request(PATH).header("X-XSRF-TOKEN", csrfToken(cookies))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .PUT(HttpRequest.BodyPublishers.ofString("""
                            {"settingKey":"site.time_zone","settingValue":"%s","valueType":"STRING"}
                            """.formatted(zone))).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);

            var html = client.send(htmlRequest("/admin/security-logs").build(), HttpResponse.BodyHandlers.ofString()).body();
            var format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            assertThat(html).contains("서비스 시간대(" + zone + ") 기준",
                    ">" + format.withZone(ZoneId.of(zone)).format(log.getCreatedAt()) + "</td>");
            assertThat(html).doesNotContain(">" + format.withZone(ZoneId.systemDefault()).format(log.getCreatedAt()) + "</td>");
        } finally {
            securityLogRepository.delete(log);
            restoreTimeZone(original);
        }
    }

    @Test
    void auditLogsArePagedTwentyPerPageNewestFirst() {
        var saved = new java.util.ArrayList<SecurityAuditLog>();
        for (int i = 0; i < 25; i++) {
            saved.add(refused("10.0.1." + i));
        }
        try {
            var newestFirst = saved.reversed().stream().map(SecurityAuditLog::getId).toList();
            var first = securityLogs.findPage(1);
            assertThat(first.getSize()).isEqualTo(AdminListSettings.DEFAULT_PAGE_SIZE).isEqualTo(20);
            assertThat(first.getTotalElements()).isEqualTo(securityLogRepository.count());
            assertThat(first.getContent()).extracting(AuditLogView::id).containsExactlyElementsOf(newestFirst.subList(0, 20));
            assertThat(securityLogs.findPage(2).getContent()).extracting(AuditLogView::id)
                    .startsWith(newestFirst.subList(20, 25).toArray(Long[]::new));
            assertThat(securityLogs.findPage(0).getNumber()).isZero();
            assertThat(securityLogs.findPage(-3).getNumber()).isZero();
        } finally {
            securityLogRepository.deleteAll(saved);
        }
    }

    @Test
    void auditLogPageSizeFollowsTheAdminPageSizeSetting() throws Exception {
        var setting = repository.findById(AdminListSettings.PAGE_SIZE_KEY).orElseThrow();
        String original = setting.getSettingValue();
        var saved = new java.util.ArrayList<SecurityAuditLog>();
        for (int i = 0; i < 6; i++) {
            saved.add(refused("10.0.2." + i));
        }
        try {
            Map<String, Integer> expected = Map.of("5", 5, " 7 ", 7, "0", 1, "-4", 1, "1000", 100,
                    "abc", 20, "", 20, "99999999999", 100);
            for (var entry : expected.entrySet()) {
                setting.setSettingValue(entry.getKey());
                repository.save(setting);
                assertThat(securityLogs.findPage(1).getSize()).as("admin.page_size=%s", entry.getKey())
                        .isEqualTo(entry.getValue());
            }

            setting.setSettingValue("5");
            repository.save(setting);
            var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
            try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
                login(client, "test-admin");
                var page = client.send(htmlRequest("/admin/security-logs").build(), HttpResponse.BodyHandlers.ofString());
                assertThat(page.statusCode()).isEqualTo(200);
                assertThat(Pattern.compile("class=\"audit-row ").matcher(page.body()).results().count()).isEqualTo(5);

                // With 5 rows per page there are at least 2 pages: page 1 is current, with links to page 2 and "다음".
                int totalPages = (int) Math.ceil(securityLogRepository.count() / 5.0);
                assertThat(page.body()).contains("aria-current=\"page\" class=\"page-current", ">1</span>",
                        "href=\"/admin/security-logs?page=2\"", "rel=\"next\"");
                assertThat(page.body()).containsPattern("aria-disabled=\"true\"\\s+class=\"page-prev");

                // A page past the end shows the last page instead of an empty table.
                var beyond = client.send(htmlRequest("/admin/security-logs?page=9999").build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(beyond.statusCode()).isEqualTo(200);
                assertThat(beyond.body()).contains(">" + totalPages + "</span>", "class=\"audit-row ")
                        .doesNotContain("표시할 감사 로그가 없습니다.");
            }
        } finally {
            setting.setSettingValue(original);
            repository.save(setting);
            securityLogRepository.deleteAll(saved);
        }
    }

    @Test
    void loginLandsOnTheDashboard() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            var loginPage = client.send(htmlRequest("/admin/login").build(), HttpResponse.BodyHandlers.ofString());
            var response = submitLogin(client, "/admin/login", loginPage.body(), "test-admin", "test-password");
            assertThat(response.statusCode()).isEqualTo(302);
            var location = URI.create(response.headers().firstValue(HttpHeaders.LOCATION).orElseThrow());
            assertThat(location.getPath()).isEqualTo(DASHBOARD);

            var dashboard = client.send(htmlRequest(location.getPath()).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(dashboard.statusCode()).isEqualTo(200);
            assertThat(dashboard.body()).contains("<title>대시보드 | Javaboard</title>", "id=\"site-summary\"");

            // Who signed in and from where, without credentials or request data.
            var audit = securityLogRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
            assertThat(audit.getAction()).isEqualTo("ADMIN_LOGIN_SUCCESS");
            assertThat(audit.isSuccess()).isTrue();
            assertThat(audit.getPath()).isEqualTo("/admin/login");
            assertThat(audit.getUser().getId()).isEqualTo(admin.getUser().getId());
            assertThat(audit.getIpAddress()).isEqualTo("127.0.0.1");
            assertThat(audit.getUserAgent()).isEqualTo("Javaboard-Integration-Test");
            assertThat(audit.getDetail()).isNull();

            var logs = client.send(htmlRequest("/admin/security-logs").build(), HttpResponse.BodyHandlers.ofString());
            assertThat(logs.body()).satisfies(inOrder(">te********<", ">ADMIN_LOGIN_SUCCESS</span>", ">/admin/login</div>"));
        }
    }

    @Test
    void auditLogExplainsAMissingAccountByOutcome() throws Exception {
        // A purged member's rows keep the outcome but lose the account link.
        var purged = securityLog(AuditAction.LOGIN_SUCCESS, "/login", true, "10.0.4.1", null);
        var failure = securityLog(AuditAction.LOGIN_FAILURE, "/login", false, "10.0.4.2", "BAD_CREDENTIALS");
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var html = client.send(htmlRequest("/admin/security-logs").build(), HttpResponse.BodyHandlers.ofString()).body();
            assertThat(html).satisfies(inOrder(
                    "title=\"실패 이력에는 계정을 기록하지 않습니다\"", ">10.0.4.*</span>",
                    "title=\"완전 삭제된 회원이라 계정 정보가 없습니다\"", ">10.0.4.*</span>"));
        } finally {
            securityLogRepository.deleteAll(List.of(purged, failure));
        }
    }

    @Test
    void dashboardShowsSummaryCountsAndRecentLogs() throws Exception {
        var change = adminLog("site.dashboard", "10.0.3.1");
        var failure = securityLog(AuditAction.LOGIN_FAILURE, "/login", false, "10.0.3.2", "BAD_CREDENTIALS");
        var old = refused("10.0.3.3");
        // Move one failure outside the 24-hour window.
        jdbcTemplate.update("UPDATE security_audit_logs SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(2))), old.getId());
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var page = client.send(htmlRequest(DASHBOARD).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(page.statusCode()).isEqualTo(200);
            var html = page.body();

            var since = Instant.now().minus(Duration.ofHours(24));
            var security = securityLogRepository.findAll();
            long recentSuccess = security.stream().filter(log -> log.isSuccess() && !log.getCreatedAt().isBefore(since)).count();
            long recentFailure = security.stream().filter(log -> !log.isSuccess() && !log.getCreatedAt().isBefore(since)).count();
            assertThat(security.stream().filter(log -> log.getId().equals(old.getId())).findFirst().orElseThrow()
                    .getCreatedAt()).isBefore(since);
            assertThat(statValue(html, "stat-settings")).isEqualTo(repository.count());
            assertThat(statValue(html, "stat-audit")).isEqualTo(auditRepository.count());
            // The sign-in above counts as a success.
            assertThat(statValue(html, "stat-success")).isEqualTo(recentSuccess).isPositive();
            assertThat(statValue(html, "stat-failure")).isEqualTo(recentFailure).isPositive();
            // The cards open the security log narrowed to what they count.
            assertThat(html).contains("href=\"/admin/security-logs?outcome=success&amp;hours=24\" id=\"stat-success\"",
                    "href=\"/admin/security-logs?outcome=failure&amp;hours=24\" id=\"stat-failure\"");

            // Recent administrators' changes only; sign-ins and failures are on the security log.
            var items = Pattern.compile("<li class=\"recent-log .*?</li>", Pattern.DOTALL).matcher(html).results()
                    .map(java.util.regex.MatchResult::group).toList();
            assertThat(items).hasSizeBetween(1, 5);
            assertThat(items.get(0)).contains(">SITE_SETTING_UPDATE</span>", ">test-admin</span>", ">/api/admin/settings</span>");
            assertThat(String.join("", items)).doesNotContain("LOGIN_FAILURE", "ADMIN_LOGIN_SUCCESS");
            assertThat(html).contains("href=\"/admin/settings\"", "href=\"/admin/audit-logs\"", "href=\"/admin/security-logs\"")
                    .doesNotContain("username=test-admin");
        } finally {
            auditRepository.delete(change);
            securityLogRepository.deleteAll(List.of(failure, old));
        }
    }

    @Test
    void moreShowsTheUserAgentAndDetailsOfOneRow() throws Exception {
        var refused = securityLogRepository.save(new SecurityAuditLog(null, AuditAction.LOGIN_FAILURE, "/admin/login", false,
                new AuditOrigin("198.51.100.9", "curl/8.5.0"), "BAD_CREDENTIALS"));
        var change = adminLog("site.name", "198.51.100.10");
        try {
            var page = send(request("/admin/security-logs", "test-admin").setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE));
            assertThat(page.body()).contains("data-api=\"../api/admin/security-logs\"",
                    "class=\"audit-more ", "data-id=\"" + refused.getId() + "\"", ">더보기</summary>",
                    "class=\"audit-more-row hidden", "colspan=\"4\"")
                    .as("the list does not carry the User-Agent").doesNotContain("curl/8.5.0");

            var lines = JsonPath.parse(get("/api/admin/security-logs/" + refused.getId() + "/details", "test-admin").body());
            assertThat(lines.read("$[*].label", List.class)).containsExactly("User-Agent", "상세");
            assertThat(lines.read("$[*].value", List.class)).containsExactly("curl/8.5.0", "BAD_CREDENTIALS");

            var admin = JsonPath.parse(get("/api/admin/audit-logs/" + change.getId() + "/details", "test-admin").body());
            assertThat(admin.read("$[*].label", List.class)).containsExactly("HTTP 방식", "대상", "User-Agent", "상세");
            assertThat(admin.read("$[1].value", String.class)).endsWith(" #site.name");
            assertThat(admin.read("$[2].value", String.class)).isEqualTo("test-agent");

            assertThat(get("/api/admin/security-logs/999999999/details", "test-admin").statusCode()).isEqualTo(404);
            assertThat(get("/api/admin/security-logs/" + refused.getId() + "/details", "test-member").statusCode()).isEqualTo(403);
        } finally {
            securityLogRepository.delete(refused);
            auditRepository.delete(change);
        }
    }

    @Test
    void theAdminAddressOpensTheSignInPageOrTheDashboard() throws Exception {
        for (String path : List.of("/admin", "/admin/")) {
            assertThat(send(htmlRequest(path)).headers().firstValue(HttpHeaders.LOCATION)).as(path)
                    .hasValueSatisfying(value -> assertThat(value).endsWith("/admin/login"));
        }
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            login(client, "test-admin");
            var home = client.send(htmlRequest("/admin").build(), HttpResponse.BodyHandlers.ofString());
            assertThat(home.statusCode()).isEqualTo(302);
            assertThat(home.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                    assertThat(value).endsWith("/admin/dashboard"));
        }
    }

    @Test
    void dashboardRequiresAnActiveAdministrator() throws Exception {
        var anonymous = send(htmlRequest(DASHBOARD));
        assertThat(anonymous.statusCode()).isEqualTo(302);
        assertThat(anonymous.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                assertThat(value).endsWith("/admin/login"));
        for (String username : List.of("test-member", "test-inactive-admin")) {
            var denied = send(request(DASHBOARD, username).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE));
            assertThat(denied.statusCode()).isEqualTo(403);
        }
        var member = org.springframework.security.core.userdetails.User.withUsername("test-member")
                .password("unused").roles("USER").build();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(member, null, member.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try {
            assertThatThrownBy(() -> dashboardController.dashboard(new org.springframework.ui.ExtendedModelMap()))
                    .isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void auditLogPageRequiresAnActiveAdministrator() throws Exception {
        var anonymous = send(htmlRequest("/admin/audit-logs"));
        assertThat(anonymous.statusCode()).isEqualTo(302);
        assertThat(anonymous.headers().firstValue(HttpHeaders.LOCATION)).hasValueSatisfying(value ->
                assertThat(value).endsWith("/admin/login"));
        for (String username : List.of("test-member", "test-inactive-admin")) {
            var denied = send(request("/admin/audit-logs", username).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE));
            assertThat(denied.statusCode()).isEqualTo(403);
        }

        var member = org.springframework.security.core.userdetails.User.withUsername("test-member")
                .password("unused").roles("USER").build();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(member, null, member.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try {
            assertThatThrownBy(() -> auditLogController.list(1, null, null, null, null, null, null, null, new org.springframework.ui.ExtendedModelMap()))
                    .isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
