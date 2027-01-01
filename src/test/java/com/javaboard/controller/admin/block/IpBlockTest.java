package com.javaboard.controller.admin.block;

import com.javaboard.service.block.AccessBlocksChangedEvent;
import com.javaboard.service.block.BlockedAddresses;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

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
    private BlockedAddresses blockedAddresses;

    @Autowired
    private ServiceTimeZone serviceTimeZone;

    @BeforeAll
    void seed() {
        menuAdmin("ipblock-admin", PASSWORD);
        protect("");
    }

    @AfterAll
    void protectAgain() {
        protect("127.0.0.1");
    }

    /** The addresses that may not be blocked: the server itself from the start, which these tests block. */
    private void protect(String addresses) {
        siteSettings().set("ip_block.protected_addresses", addresses);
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
        assertThat(refused.body()).contains("접속이 차단되었습니다", "관리자에게 문의해 주세요.").doesNotContain("테스트 봇");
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
    void anAddressNamedAsNeverToBeBlockedIsRefusedWhereverItIsBlocked() throws Exception {
        var admin = admin("ipblock-admin");
        var path = "/api/admin/ip-blocks";
        try {
            assertThat(api(admin, "PUT", path + "/protected", protectedBody("192.0.2.10\\n198.51.100.9 / 24 # 본사 <2층>")).statusCode()).isEqualTo(204);
            assertThat(get(admin, "/admin/ip-blocks").body()).contains("차단하면 안 되는 IP", "192.0.2.10\n198.51.100.0/24 # 본사 &lt;2층&gt;");

            // The address itself, a range that holds it and an address in a protected range.
            for (var address : new String[]{"192.0.2.10", "192.0.2.0/24", "198.51.100.77"}) {
                var refused = api(admin, "POST", path, block(address, null, null));
                assertThat(refused.statusCode()).as(address).isEqualTo(409);
                assertThat(refused.body()).contains("차단하면 안 되는 IP로 지정되어 있어");
            }
            // Refusing says why, where there is a reason.
            assertThat(api(admin, "POST", path, block("198.51.100.77", null, null)).body()).contains("198.51.100.0/24 (본사 <2층>).");
            assertThat(api(admin, "POST", path, block("192.0.2.10", null, null)).body()).contains(": 192.0.2.10. ");

            var other = api(admin, "POST", path, block("192.0.2.11", null, null));
            assertThat(other.statusCode()).isEqualTo(201);
            var id = JsonPath.parse(other.body()).read("$.id", Long.class);
            assertThat(api(admin, "PUT", path + "/" + id, block("192.0.2.10", null, null)).statusCode()).isEqualTo(409);

            // One that is blocked now has to be unblocked first.
            var blocked = api(admin, "PUT", path + "/protected", protectedBody("192.0.2.11"));
            assertThat(blocked.statusCode()).isEqualTo(409);
            assertThat(blocked.body()).contains("192.0.2.11", "차단 목록에서 먼저 삭제하세요");
            assertThat(api(admin, "PUT", path + "/protected", protectedBody("내 컴퓨터")).statusCode()).isEqualTo(400);
        } finally {
            protect("");
        }
        assertThat(api(admin, "POST", path, block("192.0.2.10", null, null)).statusCode()).isEqualTo(201);
    }

    @Test
    void theReasonsToPressAreAListOfItsOwn() throws Exception {
        var admin = admin("ipblock-admin");
        var path = "/api/admin/ip-blocks/reasons";
        try {
            assertThat(api(admin, "PUT", path, "{\"reasons\":\" VPN <b> \\n\\nVPN <b>\\n호스팅\"}").statusCode()).isEqualTo(204);
            assertThat(get(admin, "/admin/ip-blocks").body()).contains("차단 사유 (2)", "class=\"admin-row-button\">VPN &lt;b&gt;</button>")
                    .doesNotContain("데이터센터");
            assertThat(api(admin, "PUT", path, "{\"reasons\":\"" + "가".repeat(31) + "\"}").statusCode()).isEqualTo(400);
            assertThat(api(admin, "PUT", path, "{\"reasons\":\"\"}").statusCode()).isEqualTo(204);
            assertThat(get(admin, "/admin/ip-blocks").body()).contains("차단 사유 (0)").doesNotContain("id=\"block-reasons\"");
        } finally {
            api(admin, "PUT", path, "{\"reasons\":\"데이터센터\\n수집 봇\\n공격 시도\\n광고 글\"}");
        }
    }

    private static String protectedBody(String addresses) {
        return "{\"addresses\":\"" + addresses + "\"}";
    }
}
