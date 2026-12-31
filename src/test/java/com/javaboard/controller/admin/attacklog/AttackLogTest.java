package com.javaboard.controller.admin.attacklog;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.attacklog.AttackKind;
import com.javaboard.domain.attacklog.AttackLog;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.attacklog.AttackLogRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.attacklog.AttackCounter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * "공격 시도": requests that look like attacks are answered as ever and counted per client address, day and kind, and
 * administrators see what each address tried, shown as text, and block it from there. Usernames start with "atk-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {"javaboard.not-found.scheduled-flush=false", "javaboard.attack-log.scheduled-flush=false"})
class AttackLogTest extends BoardWebTest {

    @Autowired private AdminUserRepository adminUserRepository;
    @Autowired private AttackLogRepository attacks;
    @Autowired private AttackCounter counter;

    private HttpClient admin;

    @BeforeAll
    void seed() throws Exception {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("atk-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        admin = browser();
        login(admin, "atk-admin", PASSWORD);
    }

    @BeforeEach
    void nothingYet() {
        counter.flush();
        attacks.deleteAll();
    }

    @Test
    void anAttackIsAnsweredAsEverAndCountedOnceADayAndKind() throws Exception {
        var visitor = browser();
        assertThat(get(visitor, "/search?q=%27+or+%271%27=%271").statusCode()).isEqualTo(get(visitor, "/search?q=server").statusCode());
        get(visitor, "/search?token=do-not-keep&q=1%27+union+select+1--");
        assertThat(get(visitor, "/.env").statusCode()).isEqualTo(404);
        assertThat(get(visitor, "/x/..;/windows").statusCode()).as("refused before any page").isEqualTo(400);
        // An administrator searching the records for such text is no attack.
        get(admin, "/admin/slow-queries?q=%27+or+%271%27=%271");
        counter.flush();
        get(visitor, "/search?q=1%27+union+select+2--");
        counter.flush();

        assertThat(attacks.findAll()).extracting(AttackLog::getKind, AttackLog::getHitCount, AttackLog::getLastRequest)
                .containsExactlyInAnyOrder(tuple(AttackKind.SQL, 3L, "/search?q=1' union select 2--"),
                        tuple(AttackKind.PROBE, 1L, "/.env"),
                        tuple(AttackKind.FILE, 1L, "/x/..;/windows"));
        assertThat(attacks.findAll()).allMatch(row -> row.getIpAddress().equals("127.0.0.1") && row.getSeenOn().isAfter(LocalDate.of(2026, 1, 1)));
    }

    @Test
    void whatIsPostedIsNotLookedAt() throws Exception {
        postForm(browser(), "/login", Map.of("username", "' or 1=1--", "password", "<script>"));
        counter.flush();
        assertThat(attacks.count()).isZero();
    }

    @Test
    void administratorsSeeWhatEachAddressTriedAndBlockIt() throws Exception {
        keep("203.0.113.61", 1, AttackKind.SQL, 1200, "/search?q=1' or 1=1");
        keep("203.0.113.61", 2, AttackKind.SQL, 300, "/search?q=2' or 2=2");
        keep("203.0.113.61", 1, AttackKind.SCRIPT, 5, "/search?q=<script>alert(1)</script>");
        keep("198.51.100.61", 3, AttackKind.PROBE, 2, "/.env");

        var page = get(admin, "/admin/attack-logs?from=2025-04-01&to=2025-04-30").body();
        assertThat(page).satisfies(inOrder("198.51.100.*", "취약점 찾기", "/.env", "203.0.113.*", "1,505", "SQL 끼워 넣기", "1,500번",
                "/search?q=2&#39; or 2=2", "스크립트 심기", "5번", "&lt;script&gt;alert(1)&lt;/script&gt;"))
                .contains("IP <span class=\"address-total\">2</span>개")
                .doesNotContain("203.0.113.61", "198.51.100.61", "1&#39; or 1=1", "<script>alert(1)");
        assertThat(get(admin, "/admin/attack-logs?from=2025-04-03&to=2025-04-03").body()).contains("/.env").doesNotContain("SQL 끼워 넣기");
        assertThat(get(admin, "/admin/attack-logs?from=2025-05-01&to=2025-05-02").body()).contains("이 기간에는 기록이 없습니다.");

        var row = attacks.findAll().stream().filter(each -> each.getIpAddress().equals("203.0.113.61")).findFirst().orElseThrow().getId();
        assertThat(get(admin, "/admin/attack-logs?from=2025-04-01&to=2025-04-30&same=" + row).body())
                .contains("의 기록만 보입니다.").doesNotContain("/.env");
        assertThat(get(admin, "/admin/attack-logs?same=" + Long.MAX_VALUE).statusCode()).isEqualTo(404);

        assertThat(block(row).statusCode()).isEqualTo(204);
        try {
            assertThat(jdbcTemplate.queryForObject("SELECT reason FROM access_blocks WHERE block_value LIKE '203.0.113.61%'", String.class))
                    .isEqualTo("공격 시도");
            assertThat(get(admin, "/admin/attack-logs?from=2025-04-01&to=2025-04-30").body()).contains("차단됨");
        } finally {
            jdbcTemplate.update("DELETE FROM access_blocks WHERE block_value LIKE '203.0.113.61%'");
        }
    }

    @Test
    void theAddressScreenAddsThemUp() throws Exception {
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        for (var kind : new AttackKind[]{AttackKind.FILE, AttackKind.COMMAND}) {
            attacks.save(new AttackLog("203.0.113.62", today, kind, kind == AttackKind.FILE ? 9 : 3, "/f?x=" + kind, "python-requests/2.32",
                    Instant.now(), Instant.now()));
        }
        var row = attacks.findAll().getFirst().getId();
        assertThat(get(admin, "/admin/ip-activity/attack-logs/" + row).body())
                .contains("서버 파일 엿보기 9번, 명령 실행 3번", "/f?x=FILE", "python-requests/2.32", "/admin/attack-logs?from=");
    }

    private void keep(String ip, int day, AttackKind kind, long hits, String request) {
        var at = Instant.parse("2025-04-0" + day + "T03:00:00Z");
        attacks.save(new AttackLog(ip, LocalDate.of(2025, 4, day), kind, hits, request, "sqlmap/1.8", at, at.plusSeconds(60)));
    }

    private HttpResponse<String> block(Long row) throws Exception {
        return sendJson("POST", "/api/admin/ip-blocks/recorded", "atk-admin", PASSWORD, "{\"menu\":\"attack-logs\",\"id\":" + row + "}");
    }
}
