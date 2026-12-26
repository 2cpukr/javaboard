package com.javaboard.controller.admin.errorlog;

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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Error records: an unexpected server error is kept with its request (no query string) and the account, addresses
 * without a page answer 404 to visitors (not "sign in first") and are counted per client address and day, pages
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
    void visitorsGet404ForAddressesWithoutAPageAndEachAddressIsOneRowADay() throws Exception {
        var visitor = browser();
        for (var path : new String[]{"/err-probe/wp-admin/setup.php", "/err-probe/.env", "/api/err-probe"}) {
            assertThat(get(visitor, path).statusCode()).as(path).isEqualTo(404);
        }
        assertThat(get(member("err-member"), "/err-probe/signed-in").statusCode()).isEqualTo(404);
        notFoundCounter.flush();

        var rows = jdbcTemplate.queryForList("SELECT ip_address, hit_count, last_path FROM not_found_logs WHERE last_path LIKE '/err-probe%' "
                + "AND status = 404 AND NOT admin_area");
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
                VALUES (500, 'POST', '/err-shown', 'java.lang.NullPointerException', '값 없음', 'at Example', '127.0.0.1', ?)""",
                LocalDate.of(2026, 11, 30).atTime(23, 59));
        for (var ip : new String[]{"203.0.113.41", "203.0.113.42"}) {
            jdbcTemplate.update("INSERT INTO not_found_logs (ip_address, seen_on, status, admin_area, hit_count, "
                    + "last_path, first_seen_at, last_seen_at) VALUES (?, DATE '2026-11-30', 404, FALSE, ?, '/xmlrpc.php', "
                    + "TIMESTAMP '2026-11-30 10:00:00', TIMESTAMP '2026-11-30 11:00:00')", ip, ip.endsWith("41") ? 1500 : 7);
        }
        var admin = browser();
        login(admin, "err-admin", PASSWORD);
        var blocked = sendJson("POST", "/api/admin/ip-blocks", "err-admin", PASSWORD,
                "{\"address\":\"203.0.113.42\",\"reason\":null,\"expiresOn\":null}");
        assertThat(blocked.statusCode()).as(blocked.body()).isEqualTo(201);

        var errors = get(admin, "/admin/error-logs?from=2026-11-30&to=2026-11-30");
        assertThat(errors.statusCode()).isEqualTo(200);
        assertThat(errors.body()).contains("POST /err-shown", "NullPointerException", "값 없음", "error-stack-details")
                .doesNotContain("at Example");
        assertThat(get(admin, "/admin/error-logs?from=2026-12-01&to=2026-12-01").body()).doesNotContain("/err-shown");
        var id = jdbcTemplate.queryForObject("SELECT id FROM error_logs WHERE path = '/err-shown'", Long.class);
        var stack = getJson(admin, "/api/admin/error-logs/" + id + "/stack-trace");
        assertThat(stack.statusCode()).as(stack.body()).isEqualTo(200);
        assertThat(stack.body()).contains("\"stackTrace\":\"at Example\"");
        assertThat(getJson(admin, "/api/admin/error-logs/" + (id + 1000) + "/stack-trace").statusCode()).isEqualTo(404);
        assertThat(getJson(browser(), "/api/admin/error-logs/" + id + "/stack-trace").statusCode()).isIn(401, 403);

        var addresses = get(admin, "/admin/error-logs?view=not-found&from=2026-11-30&to=2026-11-30").body();
        var often = notFoundId("203.0.113.41");
        var blockedOne = notFoundId("203.0.113.42");
        assertThat(addresses).contains("203.0.113.*", "1,500", "/xmlrpc.php", "data-id=\"" + often + "\"", "차단됨")
                .doesNotContain("203.0.113.41", "203.0.113.42", "data-id=\"" + blockedOne + "\"");
        assertThat(addresses.indexOf("/not-found/" + often + "/personal")).isPositive()
                .isLessThan(addresses.indexOf("/not-found/" + blockedOne + "/personal"));

        // One that may not be blocked is refused, and the answer tells no address either.
        protect("203.0.113.41");
        try {
            var refused = block(often);
            assertThat(refused.statusCode()).isEqualTo(409);
            assertThat(refused.body()).contains("차단하면 안 되는 IP").doesNotContain("203.0.113");
        } finally {
            protect("127.0.0.1");
        }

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

    /** Requests of the admin area are in its own lists, refused ones (403) apart from the unknown addresses (404). */
    @Test
    void refusedRequestsAndTheAdminAreasHaveTheirOwnLists() throws Exception {
        assertThat(get(browser(), "/admin/err-area-probe").statusCode()).isEqualTo(404);
        var member = member("err-member");
        assertThat(location(get(member, "/admin/members"))).startsWith("/admin/login");
        // An outdated form is refused too, but no page was closed to the account.
        assertThat(postForm(member, "/admin/err-outdated-form", Map.of()).statusCode()).isIn(302, 403);
        notFoundCounter.flush();

        assertThat(lastPaths(404, true)).contains("/admin/err-area-probe");
        assertThat(lastPaths(403, true)).contains("/admin/members").doesNotContain("/admin/err-outdated-form");
        assertThat(lastPaths(404, false)).noneMatch(path -> path.startsWith("/admin"));

        var admin = browser();
        login(admin, "err-admin", PASSWORD);
        assertThat(get(admin, "/admin/error-logs?view=admin-forbidden").body()).contains("관리자 권한 없음", "/admin/members");
        assertThat(get(admin, "/admin/error-logs?view=forbidden").body()).doesNotContain("/admin/members</span>");
    }

    /** The days of a period are added up per address, with the newest day's last path. */
    @Test
    void aPeriodAddsUpItsDays() throws Exception {
        for (var day : new int[]{1, 2, 3}) {
            jdbcTemplate.update("INSERT INTO not_found_logs (ip_address, seen_on, status, admin_area, hit_count, last_path, "
                    + "first_seen_at, last_seen_at) VALUES ('203.0.113.51', ?, 403, FALSE, ?, ?, ?, ?)",
                    LocalDate.of(2025, 3, day), day * 1000, "/err-day-" + day,
                    LocalDate.of(2025, 3, day).atTime(10, 0), LocalDate.of(2025, 3, day).atTime(11, 0));
        }
        var admin = browser();
        login(admin, "err-admin", PASSWORD);

        assertThat(get(admin, "/admin/error-logs?view=forbidden&from=2025-03-01&to=2025-03-02").body())
                .contains("3,000", "/err-day-2", "IP <span class=\"address-total\">1</span>개")
                .doesNotContain("/err-day-1", "/err-day-3");
        assertThat(block(jdbcTemplate.queryForObject("SELECT id FROM not_found_logs WHERE last_path = '/err-day-2'",
                Long.class)).statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT reason FROM access_blocks WHERE block_value LIKE '203.0.113.51%'",
                String.class)).isEqualTo("권한 없음(403) 반복");
        jdbcTemplate.update("DELETE FROM access_blocks WHERE block_value LIKE '203.0.113.51%'");
    }

    private List<String> lastPaths(int status, boolean adminArea) {
        return jdbcTemplate.queryForList("SELECT last_path FROM not_found_logs WHERE status = ? AND admin_area = ?",
                String.class, status, adminArea);
    }

    private Long notFoundId(String ip) {
        return jdbcTemplate.queryForObject("SELECT id FROM not_found_logs WHERE ip_address = ?", Long.class, ip);
    }

    private HttpResponse<String> block(Long row) throws Exception {
        return sendJson("POST", "/api/admin/ip-blocks/recorded", "err-admin", PASSWORD,
                "{\"menu\":\"error-logs\",\"id\":" + row + "}");
    }

    private void protect(String address) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = 'ip_block.protected_addresses'", address);
    }
}
