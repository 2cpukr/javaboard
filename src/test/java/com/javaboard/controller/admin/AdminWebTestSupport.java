package com.javaboard.controller.admin;

import com.javaboard.controller.admin.audit.AdminAuditLogController;
import com.javaboard.controller.admin.dashboard.AdminDashboardController;
import com.javaboard.controller.admin.settings.SiteSettingAdminController;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.auditlog.AdminAuditLogReader;
import com.javaboard.service.auditlog.SecurityAuditLogReader;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.footer.FooterExtras;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.settings.SiteLanguage;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.DocumentContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Shared accounts and helpers for the settings, dashboard and security tests of the admin area. Subclasses without
 * mock beans share one Spring context, so the seed finds existing accounts instead of creating them twice.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AdminWebTestSupport extends WebIntegrationTest {

    protected static final String PATH = "/api/admin/settings";

    protected static final String PAGE = "/admin/settings";

    protected static final String DASHBOARD = "/admin/dashboard";

    /** A free-text setting the tests change and put back (seeded empty). */
    protected static final String TEST_KEY = FooterExtras.TEXT;

    protected static final String PUT_BODY = """
            {"settingKey":"footer.text","settingValue":"tested"}
            """;

    @Autowired
    protected SiteSettingRepository repository;

    @Autowired
    protected AdminAuditLogRepository auditRepository;

    @Autowired
    protected SecurityAuditLogRepository securityLogRepository;

    @Autowired
    protected AuditRecorder auditRecorder;

    @Autowired
    protected AdminAuditLogReader auditLogs;

    @Autowired
    protected SecurityAuditLogReader securityLogs;

    @Autowired
    protected TransactionTemplate transactionTemplate;

    @Autowired
    protected SiteSettingAdminController controller;

    @Autowired
    protected AdminAuditLogController auditLogController;

    @Autowired
    protected AdminDashboardController dashboardController;

    @Autowired
    protected ServiceTimeZone serviceTimeZone;

    @Autowired
    protected SiteLanguage siteLanguage;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected AdminUserRepository adminUserRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    protected AdminUser admin;

    @BeforeAll
    void seedDatabaseAccounts() {
        String hash = passwordEncoder.encode("test-password");
        admin = saveAdmin("test-admin", hash, "ADMIN", "ACTIVE", true);
        saveAdmin("test-super-admin", hash, "SUPER_ADMIN", "ACTIVE", true);
        saveAdmin("test-inactive-admin", hash, "ADMIN", "ACTIVE", false);
        saveAdmin("test-session-admin", hash, "ADMIN", "ACTIVE", true);
        saveAdmin("test-disabled-user", hash, "ADMIN", "BLOCKED", true);
        if (userRepository.findByUsername("test-member").isEmpty()) {
            userRepository.save(new com.javaboard.domain.member.User("test-member", hash));
        }
    }

    /** Finds or creates the account, so several test classes sharing a context can seed the same names. */
    protected AdminUser saveAdmin(String username, String hash, String role, String status, boolean active) {
        var existing = userRepository.findByUsername(username).flatMap(found -> adminUserRepository.findByUser_Id(found.getId()));
        if (existing.isPresent()) {
            return existing.get();
        }
        var user = new com.javaboard.domain.member.User(username, hash);
        user.setStatus(MemberStatus.valueOf(status));
        var account = new AdminUser(userRepository.save(user), AdminRole.valueOf(role));
        account.setIsActive(active);
        return grantAllAdminMenus(adminUserRepository.save(account));
    }

    protected static long statValue(String html, String cardId) {
        var matcher = Pattern.compile("id=\"" + cardId + "\".*?class=\"stat-value[^\"]*\">(\\d+)<", Pattern.DOTALL)
                .matcher(html);
        assertThat(matcher.find()).as("stat card %s", cardId).isTrue();
        return Long.parseLong(matcher.group(1));
    }

    protected void login(HttpClient client, String username) throws Exception {
        login(client, username, "test-password");
    }

    protected HttpResponse<String> submitLogin(HttpClient client, String path, String html, String username, String password)
            throws Exception {
        var csrf = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
        assertThat(csrf.find()).isTrue();
        var login = htmlRequest(path)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString("username=" + username + "&password=" + password
                        + "&_csrf=" + URLEncoder.encode(csrf.group(1), StandardCharsets.UTF_8)))
                .build();
        return client.send(login, HttpResponse.BodyHandlers.ofString());
    }

    protected String csrfToken(CookieManager cookies) {
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
                .findFirst().orElseThrow().getValue();
    }

    protected void assertSecurityAudit(String action, String path, String reason) {
        assertSecurityAudit(action, path, reason, null);
    }

    /**
     * The latest security log row is this failure from the test client, on the account {@code username} (a failed
     * sign-in names the account it was tried on) or on none (null).
     */
    protected void assertSecurityAudit(String action, String path, String reason, String username) {
        var audit = securityLogRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
        assertThat(audit.getAction()).isEqualTo(action);
        assertThat(audit.getPath()).isEqualTo(path);
        assertThat(audit.getDetail()).isEqualTo(reason);
        assertThat(audit.isSuccess()).isFalse();
        assertThat(audit.getIpAddress()).isEqualTo("127.0.0.1");
        assertThat(audit.getUserAgent()).isEqualTo("Javaboard-Integration-Test");
        Long userId = jdbcTemplate.queryForObject("SELECT user_id FROM security_audit_logs WHERE id = ?", Long.class,
                audit.getId());
        if (username == null) {
            assertThat(userId).isNull();
        } else {
            assertThat(userId).isEqualTo(jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = ?",
                    Long.class, username));
        }
    }

    /** Puts the service time zone setting back (null: the seeded default) and drops the audits of changing it. */
    protected void restoreTimeZone(String value) {
        restoreSetting(ServiceTimeZone.KEY, value != null ? value : ServiceTimeZone.DEFAULT.getId());
        serviceTimeZone.evict();
    }

    /** Puts the page language setting back (null: the seeded default) and drops the audits of changing it. */
    protected void restoreLanguage(String value) {
        restoreSetting(SiteLanguage.KEY, value != null ? value : SiteLanguage.DEFAULT);
        siteLanguage.evict();
    }

    /** Puts a setting value back directly (no validation) and drops the audits of changing it. */
    protected void restoreSetting(String key, String value) {
        var setting = repository.findById(key).orElseGet(() -> new SiteSetting(key, "", "STRING", null));
        setting.setSettingValue(value);
        repository.save(setting);
        auditRepository.deleteAll(auditLogsFor(key));
    }

    protected List<AdminAuditLog> auditLogsFor(String key) {
        return auditRepository.findAll().stream()
                .filter(log -> key.equals(log.getTargetId()))
                .toList();
    }

    protected DocumentContext assertProblem(HttpResponse<String> response, int status, String detail) {
        var problem = assertProblemAt(response, status, PATH);
        assertThat(problem.read("$.detail", String.class)).isEqualTo(detail);
        return problem;
    }

    protected HttpResponse<String> get(String path, String username) throws IOException, InterruptedException {
        return send(request(path, username));
    }

    protected HttpResponse<String> put(String username, String body, boolean withCsrf) throws IOException, InterruptedException {
        return put(username, body, withCsrf, MediaType.APPLICATION_JSON_VALUE);
    }

    protected HttpResponse<String> put(String username, String body, boolean withCsrf, String contentType)
            throws IOException, InterruptedException {
        var request = request(PATH, username)
                .header("Content-Type", contentType)
                .PUT(HttpRequest.BodyPublishers.ofString(body));
        if (withCsrf) {
            addCsrf(request, username);
        }
        return send(request);
    }

    protected void addCsrf(HttpRequest.Builder request, String username) throws IOException, InterruptedException {
        withCsrf(request, username, "test-password");
    }

    protected HttpRequest.Builder request(String path, String username) {
        return request(path, username, "test-password");
    }
}
