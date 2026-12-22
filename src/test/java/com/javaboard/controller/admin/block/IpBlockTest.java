package com.javaboard.controller.admin.block;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.block.AccessBlocksChangedEvent;
import com.javaboard.service.block.BlockedAddresses;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IP blocks: administrators with the menu add, change and remove IPv4 addresses and ranges; the public site refuses
 * them with 403 while the admin area stays open. Tests run from 127.0.0.1, so every block is removed after each test.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IpBlockTest extends WebIntegrationTest {

    private static final String PASSWORD = "IpBlock!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private BlockedAddresses blockedAddresses;

    @Autowired
    private ServiceTimeZone serviceTimeZone;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("ipblock-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("ipblock-plain-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    @AfterEach
    void unblock() {
        jdbcTemplate.update("DELETE FROM access_blocks");
        blockedAddresses.onChanged(new AccessBlocksChangedEvent());
    }

    /** An administrator signed in through a browser session (still possible while 127.0.0.1 is blocked). */
    private HttpClient admin(String username) throws Exception {
        var client = browser();
        login(client, username, PASSWORD);
        assertThat(get(client, "/admin/ip-blocks").statusCode()).isIn(200, 403);
        return client;
    }

    private HttpResponse<String> api(HttpClient admin, String method, String path, String body) throws Exception {
        var request = request(path).header("X-XSRF-TOKEN", xsrfToken(admin))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            request.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        }
        return admin.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String block(String address, String reason, String expiresOn) {
        return """
                {"address":"%s","reason":%s,"expiresOn":%s}""".formatted(address,
                reason == null ? "null" : "\"" + reason + "\"", expiresOn == null ? "null" : "\"" + expiresOn + "\"");
    }

    private int siteStatus(String path) throws Exception {
        return get(browser(), path).statusCode();
    }

    @Test
    void aBlockedAddressIsRefusedOnTheSiteButNotInTheAdminArea() throws Exception {
        var admin = admin("ipblock-admin");
        assertThat(siteStatus("/")).isEqualTo(200);

        var created = api(admin, "POST", "/api/admin/ip-blocks", block("127.0.0.1", "테스트 봇", null));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(JsonPath.parse(created.body()).read("$.address", String.class)).isEqualTo("127.0.0.1/32");
        assertThat(JsonPath.parse(created.body()).read("$.coversViewer", Boolean.class)).isTrue();
        long id = JsonPath.parse(created.body()).read("$.id", Long.class);
        assertThat(lastAudit("IP_BLOCK_CREATE")).containsEntry("target_id", String.valueOf(id));

        var refused = get(browser(), "/");
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("접근이 차단되었습니다").doesNotContain("테스트 봇");
        assertThat(refused.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValue("no-store");
        for (var path : new String[]{"/login", "/register", "/boards/none", "/site-ui/common.js", "/messages/inbox"}) {
            assertThat(siteStatus(path)).as(path).isEqualTo(403);
        }
        // An outside watcher is still answered.
        assertThat(siteStatus("/healthz")).isEqualTo(200);
        // The admin area stays open, sign-in included.
        assertThat(siteStatus("/admin/login")).isEqualTo(200);
        var page = get(admin, "/admin/ip-blocks");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("127.0.0.1/32", "테스트 봇", "내 IP 포함", "차단 중", "계속");

        var removed = api(admin, "DELETE", "/api/admin/ip-blocks/" + id, null);
        assertThat(removed.statusCode()).isEqualTo(204);
        assertThat(lastAudit("IP_BLOCK_DELETE")).containsEntry("target_id", String.valueOf(id));
        assertThat(siteStatus("/")).isEqualTo(200);
    }

    @Test
    void aRangeIsStoredFromItsFirstAddressAndCanBeChanged() throws Exception {
        var admin = admin("ipblock-admin");
        var created = api(admin, "POST", "/api/admin/ip-blocks", block("127.0.0.77 / 24", null, null));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var json = JsonPath.parse(created.body());
        assertThat(json.read("$.address", String.class)).isEqualTo("127.0.0.0/24");
        assertThat(json.read("$.first", String.class)).isEqualTo("127.0.0.0");
        assertThat(json.read("$.last", String.class)).isEqualTo("127.0.0.255");
        assertThat(json.read("$.size", Long.class)).isEqualTo(256);
        long id = json.read("$.id", Long.class);
        assertThat(siteStatus("/")).isEqualTo(403);

        // Moved to another range: this address is free again.
        var changed = api(admin, "PUT", "/api/admin/ip-blocks/" + id, block("10.1.2.3/16", "스캐너", null));
        assertThat(changed.statusCode()).as(changed.body()).isEqualTo(200);
        assertThat(JsonPath.parse(changed.body()).read("$.address", String.class)).isEqualTo("10.1.0.0/16");
        assertThat(lastAudit("IP_BLOCK_UPDATE")).containsEntry("target_id", String.valueOf(id));
        assertThat(siteStatus("/")).isEqualTo(200);
        assertThat(jdbcTemplate.queryForList("SELECT block_value FROM access_blocks", String.class)).containsExactly("10.1.0.0/16");

        // The same range twice, or a wrong one, is refused.
        var duplicate = api(admin, "POST", "/api/admin/ip-blocks", block("10.1.200.1/16", null, null));
        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat(duplicate.body()).contains("이미 등록된 IP 대역입니다: 10.1.0.0/16");
        for (var invalid : new String[]{"300.1.1.1", "10.0.0.0/4", "::1", "abc"}) {
            var refused = api(admin, "POST", "/api/admin/ip-blocks", block(invalid, null, null));
            assertThat(refused.statusCode()).as(invalid).isEqualTo(400);
            assertThat(refused.body()).as(invalid).contains("192.168.1.0/24처럼");
        }
        assertThat(api(admin, "POST", "/api/admin/ip-blocks", block("", null, null)).statusCode()).isEqualTo(400);
        assertThat(api(admin, "PUT", "/api/admin/ip-blocks/999999", block("1.2.3.4", null, null)).statusCode()).isEqualTo(404);
    }

    @Test
    void aBlockEndsAfterItsLastDay() throws Exception {
        var admin = admin("ipblock-admin");
        var today = LocalDate.now(serviceTimeZone.zone());
        var created = api(admin, "POST", "/api/admin/ip-blocks", block("127.0.0.1", null, today.toString()));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(JsonPath.parse(created.body()).read("$.expiresOn", String.class)).isEqualTo(today.toString());
        assertThat(siteStatus("/")).as("blocked through today").isEqualTo(403);

        long id = JsonPath.parse(created.body()).read("$.id", Long.class);
        var ended = api(admin, "PUT", "/api/admin/ip-blocks/" + id, block("127.0.0.1", null, today.minusDays(1).toString()));
        assertThat(ended.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(ended.body()).read("$.active", Boolean.class)).isFalse();
        assertThat(siteStatus("/")).isEqualTo(200);
        assertThat(get(admin, "/admin/ip-blocks").body()).contains("만료", today.minusDays(1).toString());
    }

    @Test
    void anAdministratorWithoutTheMenuIsRefused() throws Exception {
        var plain = admin("ipblock-plain-admin");
        assertThat(get(plain, "/admin/ip-blocks").statusCode()).isEqualTo(403);
        assertThat(get(plain, "/admin/dashboard").body()).doesNotContain("/admin/ip-blocks");
        assertThat(api(plain, "POST", "/api/admin/ip-blocks", block("1.2.3.4", null, null)).statusCode()).isEqualTo(403);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM access_blocks", Integer.class)).isZero();
    }
}
