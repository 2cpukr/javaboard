package com.javaboard.controller.admin.errorlog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.errorlog.NotFoundCounter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Error records: an unexpected server error is kept with its request (no query string) and the account, addresses
 * without a page answer 404 to visitors (not "sign in first") and are counted per client address and month, pages
 * that exist still send visitors to sign in, and administrators see both lists on "오류 기록". Usernames start with
 * "err-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Import(ErrorLogTest.Failing.class)
@TestPropertySource(properties = "javaboard.not-found.scheduled-flush=false")
class ErrorLogTest extends BoardWebTest {

    /** A page that always fails, standing in for a bug. */
    @RestController
    static class Failing {
        @GetMapping("/err-test/broken")
        String broken() {
            throw new IllegalStateException("고장 난 화면");
        }
    }

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private NotFoundCounter notFoundCounter;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @BeforeAll
    void seed() {
        members(Map.of("err-member", "오류회원"));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("err-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @Test
    void anUnexpectedErrorIsKeptWithItsRequestAndAccountButNotTheQuery() throws Exception {
        var response = get(member("err-member"), "/err-test/broken?token=do-not-keep");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain("고장 난 화면");
        var row = jdbcTemplate.queryForMap("SELECT * FROM error_logs WHERE path = '/err-test/broken'");
        assertThat(row.get("status")).isEqualTo(500);
        assertThat(row.get("method")).isEqualTo("GET");
        assertThat(row.get("exception_type")).isEqualTo(IllegalStateException.class.getName());
        assertThat(row.get("message")).isEqualTo("고장 난 화면");
        assertThat((String) row.get("stack_trace")).contains("ErrorLogTest$Failing.broken");
        assertThat(String.valueOf(row.get("user_id"))).isEqualTo(userId("err-member"));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM error_logs WHERE path LIKE '%do-not-keep%' "
                + "OR message LIKE '%do-not-keep%'", Integer.class)).isZero();
    }

    @Test
    void visitorsGet404ForAddressesWithoutAPageAndEachAddressIsCountedOnceAMonth() throws Exception {
        var visitor = browser();
        for (var path : new String[]{"/err-probe/wp-admin/setup.php", "/err-probe/.env", "/api/err-probe"}) {
            assertThat(get(visitor, path).statusCode()).as(path).isEqualTo(404);
        }
        assertThat(get(member("err-member"), "/err-probe/signed-in").statusCode()).isEqualTo(404);
        notFoundCounter.flush();

        var rows = jdbcTemplate.queryForList("SELECT ip_address, hit_count, last_path FROM not_found_logs WHERE last_path LIKE '/err-probe%'");
        assertThat(rows).hasSize(1);
        assertThat((Long) rows.getFirst().get("hit_count")).isGreaterThanOrEqualTo(4);
        assertThat(rows.getFirst().get("last_path")).isEqualTo("/err-probe/signed-in");
    }

    @Test
    void pagesThatExistStillAskVisitorsToSignIn() throws Exception {
        HttpResponse<String> page = get(browser(), "/my/profile");
        assertThat(page.statusCode()).isEqualTo(302);
        assertThat(location(page)).startsWith("/login");
        assertThat(get(browser(), "/api/admin/members").statusCode()).isEqualTo(401);
        HttpResponse<String> admin = get(browser(), "/admin/members");
        assertThat(admin.statusCode()).isEqualTo(302);
        assertThat(location(admin)).startsWith("/admin/login");
    }

    @Test
    void administratorsSeeServerErrorsAndTheAddressesToBlock() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO error_logs (status, method, path, exception_type, message, stack_trace, ip_address, created_at)
                VALUES (500, 'POST', '/err-shown', 'java.lang.NullPointerException', '값 없음', 'at Example', '127.0.0.1',
                        TIMESTAMP '2026-12-01 10:00:00')""");
        var month = java.time.YearMonth.now(storageTimeZone.zone());
        for (var ip : new String[]{"203.0.113.41", "203.0.113.42"}) {
            jdbcTemplate.update("INSERT INTO not_found_logs (ip_address, month_start, hit_count, last_path, first_seen_at, "
                    + "last_seen_at) VALUES (?, ?, ?, '/xmlrpc.php', TIMESTAMP '2026-12-01 10:00:00', "
                    + "TIMESTAMP '2026-12-01 11:00:00')", ip, month.atDay(1), ip.endsWith("41") ? 1500 : 7);
        }
        var admin = browser();
        login(admin, "err-admin", PASSWORD);
        var blocked = sendJson("POST", "/api/admin/ip-blocks", "err-admin", PASSWORD,
                "{\"address\":\"203.0.113.42\",\"reason\":null,\"expiresOn\":null}");
        assertThat(blocked.statusCode()).as(blocked.body()).isEqualTo(201);

        var errors = get(admin, "/admin/error-logs");
        assertThat(errors.statusCode()).isEqualTo(200);
        assertThat(errors.body()).contains("POST /err-shown", "NullPointerException", "값 없음", "error-stack-details")
                .doesNotContain("at Example");
        var id = jdbcTemplate.queryForObject("SELECT id FROM error_logs WHERE path = '/err-shown'", Long.class);
        var stack = getJson(admin, "/api/admin/error-logs/" + id + "/stack-trace");
        assertThat(stack.statusCode()).as(stack.body()).isEqualTo(200);
        assertThat(stack.body()).contains("\"stackTrace\":\"at Example\"");
        assertThat(getJson(admin, "/api/admin/error-logs/" + (id + 1000) + "/stack-trace").statusCode()).isEqualTo(404);
        assertThat(getJson(browser(), "/api/admin/error-logs/" + id + "/stack-trace").statusCode()).isIn(401, 403);

        var addresses = get(admin, "/admin/error-logs?view=not-found").body();
        var often = notFoundId("203.0.113.41");
        var blockedOne = notFoundId("203.0.113.42");
        assertThat(addresses).contains("203.0.113.*", "1,500", "/xmlrpc.php", "data-id=\"" + often + "\"", "차단됨")
                .doesNotContain("203.0.113.41", "203.0.113.42", "data-id=\"" + blockedOne + "\"");
        assertThat(addresses.indexOf("/not-found/" + often + "/personal")).isPositive()
                .isLessThan(addresses.indexOf("/not-found/" + blockedOne + "/personal"));

        // "차단" sends the row; the answer tells no address, also when it is blocked already.
        assertThat(block(often).statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT reason FROM access_blocks WHERE block_value LIKE '203.0.113.41%'", String.class))
                .isEqualTo("없는 주소(404) 반복");
        var again = block(blockedOne);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("이미 차단한 IP입니다.").doesNotContain("203.0.113");
        assertThat(block(Long.MAX_VALUE).statusCode()).isEqualTo(404);
        jdbcTemplate.update("DELETE FROM access_blocks WHERE block_value LIKE '203.0.113.41%'");
        sendJson("DELETE", "/api/admin/ip-blocks/" + jdbcTemplate.queryForObject(
                "SELECT id FROM access_blocks WHERE block_value LIKE '203.0.113.42%'", Long.class), "err-admin", PASSWORD, "");
    }

    private Long notFoundId(String ip) {
        return jdbcTemplate.queryForObject("SELECT id FROM not_found_logs WHERE ip_address = ?", Long.class, ip);
    }

    private HttpResponse<String> block(Long row) throws Exception {
        return sendJson("POST", "/api/admin/ip-blocks/recorded", "err-admin", PASSWORD,
                "{\"menu\":\"error-logs\",\"id\":" + row + "}");
    }
}
