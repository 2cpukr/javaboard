package com.javaboard.controller.admin.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.config.WarmUp;
import com.javaboard.domain.analytics.UserAgentIpStat;
import com.javaboard.domain.common.Sha256;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.analytics.UserAgentIpStatRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.analytics.UserAgentAddressCounter;
import com.javaboard.service.analytics.UserAgentCounter;
import com.javaboard.service.block.UserAgentRules;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/** "User-Agent로 IP 보기": where a User-Agent came from, and finding the rare ones. Usernames start with "agentip-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AgentAddressesTest extends WebIntegrationTest {

    private static final String PASSWORD = "AgentIp!pass1";
    private static final String ADMIN = "agentip-admin";
    /** May look at the User-Agent statistics only. */
    private static final String READER = "agentip-reader";
    private static final String GPT_BOT = "Mozilla/5.0 (agentip; compatible; GPTBot/1.4; +https://openai.com/gptbot)";
    private static final String GOOGLE = "Mozilla/5.0 (agentip; compatible; Googlebot/2.1; +http://www.google.com/bot.html)";
    private static final String PROGRAM = "agentip-requests/2.32.3";
    private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/998.0.0.0 Safari/537.36";
    private static final String WINDOWS_95 = "Mozilla/4.0 (compatible; MSIE 5.5; Windows 95; agentip)";

    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transaction;
    @Autowired private UserAgentCounter agents;
    @Autowired private UserAgentAddressCounter addresses;
    @Autowired private UserAgentIpStatRepository stats;
    @Autowired private RateLimitRecorder recorder;
    @Autowired private StorageTimeZone storageTimeZone;
    @Autowired private OpenedPersonal opened;

    @BeforeAll
    void seed() {
        menuAdmin(ADMIN, PASSWORD);
        var reader = members().admin(READER, PASSWORD, AdminRole.ADMIN);
        transaction.executeWithoutResult(status -> entityManager.persist(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE,
                "agent-stats", AclPermission.READ, AclSubjectType.ADMIN, String.valueOf(reader.getId()))));
        came(GPT_BOT, "198.19.31.7", 5);
        came(GPT_BOT, "198.19.31.8", 4);
        came(GPT_BOT, "198.19.32.9", 2);
        came(PROGRAM, "198.19.33.1", 19);
        came(PROGRAM, "198.19.34.1", 1);
        came(CHROME, "198.19.35.1", 2);
        came(CHROME, "198.19.36.1", 1);
        came(WINDOWS_95, "198.19.37.1", 1);
        came(GOOGLE, "198.19.38.1", 1);
        came(WarmUp.USER_AGENT, "127.0.0.1", 1);
        flush();
        recorder.wentOver(RateLimitArea.WEB, "198.19.31.8", null, Duration.ofMinutes(5));
    }

    private void came(String userAgent, String ip, int times) {
        for (int i = 0; i < times; i++) {
            agents.count(userAgent, false);
            addresses.count(userAgent, ip, false);
        }
    }

    private void flush() {
        agents.flush();
        addresses.flush();
    }

    @BeforeEach
    void nothingOpened() {
        opened.clear();
    }

    @Test
    void aRobotsAddressesAreGroupedByRangeMostRequestsFirst() throws Exception {
        var page = html(page(GPT_BOT), ADMIN);
        assertThat(page).satisfies(inOrder("admin-head-back\">User-Agent 통계", "봇 차단 →", "IP 차단 →", "GPTBot/1.4", "로봇 (챗GPT봇)", "거짓일 수도",
                "11번, 차단한 것 0번", "3개, 대역 2곳", "요청의 81%가 한 대역(198.19.31.*)에서 왔습니다", "봇 차단 안 함", "IP 1개 스로틀링으로 막는 중",
                "봇 차단에 이름(GPTBot)을 넣는 편이", "198.19.31.*", "접기", ">2개<", "81%", ">9<", ">1번<", "개인정보 보기", ">5<", ">4<",
                "198.19.32.*", "IP 펼치기", ">1개<", "18%", ">2<"));
        assertThat(page).as("masked").doesNotContain("198.19.31.7", "198.19.31.8", "198.19.32.9");
        assertThat(page).as("links to the address's records").containsPattern("/admin/ip-activity/agent-ips/\\d+\"");
    }

    @Test
    void theAdviceFitsWhoSentIt() throws Exception {
        assertThat(html(page(PROGRAM), ADMIN)).contains("요청의 95%가 IP 하나에서 왔습니다", "막으려면 IP 차단이 낫습니다. 이름(agentip-requests)");
        assertThat(html(page(CHROME), ADMIN)).contains("브라우저 (Chrome, Windows)", "보통 방문자도 막힙니다", "2개, 대역 2곳");
        assertThat(html(page(WINDOWS_95), ADMIN)).contains("프로그램이 지어낸 이름일 수 있습니다", "오래된 이름(Windows 95)");
        assertThat(html(page(GOOGLE), ADMIN)).contains("막으면 검색에서 빠질 수 있습니다");
        assertThat(html(page(WarmUp.USER_AGENT), ADMIN)).contains("막지 마세요");
        siteSettings().set(UserAgentRules.RULES_KEY, "GPTBot");
        try {
            assertThat(html(page(GPT_BOT), ADMIN)).contains("봇 차단함 · GPTBot").doesNotContain("agent-advice");
        } finally {
            siteSettings().set(UserAgentRules.RULES_KEY, "");
        }
    }

    @Test
    void openingAnAddressIsAuditedAndShowsItEverywhere() throws Exception {
        var row = jdbcTemplate.queryForObject("SELECT MAX(id) FROM user_agent_ip_stats WHERE ip_address = '198.19.31.7'", Long.class);
        assertThat(open(row, READER).statusCode()).as("looking whole needs MANAGE").isEqualTo(403);
        assertThat(open(row, ADMIN).body()).isEqualTo("{\"ip\":\"198.19.31.7\"}");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM admin_audit_logs WHERE action = 'LOG_ADDRESS_VIEW' "
                + "AND target_id = 'agent-ips:" + row + "'", Integer.class)).isEqualTo(1);
        assertThat(html(page(GPT_BOT), ADMIN)).contains("198.19.31.7<").doesNotContain("198.19.31.8<");
        assertThat(html("/admin/ip-activity/agent-ips/" + row, ADMIN)).contains("admin-head-back\">User-Agent 통계", "사이트 접속",
                "요청 5, 봇 차단으로 막은 것 0", "사이트 접속 5번", "로봇 (챗GPT봇)");
    }

    @Test
    void withoutTheThrottlingMenuNothingIsSaidOfIt() throws Exception {
        assertThat(html(page(GPT_BOT), READER)).contains("198.19.31.*", "admin-read-only")
                .doesNotContain("스로틀링으로 막는 중", ">스로틀링</th>", "봇 차단 →", "IP 차단 →");
        assertThat(get("/admin/agent-stats/999999999", READER).statusCode()).isEqualTo(404);
    }

    @Test
    void aRareUserAgentIsFoundByAPartOfItOrAsAnOldBrowser() throws Exception {
        var found = html("/admin/agent-stats?q=windows+95%3B+AGENTIP", ADMIN);
        assertThat(found).contains("찾은 User-Agent 1개", WINDOWS_95, "old-badge").doesNotContain(PROGRAM);
        assertThat(html("/admin/agent-stats?q=agentip%25", ADMIN)).as("% is no wildcard").contains("찾은 User-Agent가 없습니다.");
        assertThat(html("/admin/agent-stats?old=true", ADMIN)).contains("오래된 브라우저 ", WINDOWS_95, "aria-pressed=\"true\"")
                .doesNotContain(PROGRAM, "Chrome/998");
        assertThat(html("/admin/agent-stats?old=true&q=agentip&month=2020-01", ADMIN)).contains("찾은 User-Agent가 없습니다.");
    }

    @Test
    void everyVisitorsRequestIsCountedPerDayAndAddress() throws Exception {
        var browser = "Mozilla/5.0 (X11; Linux x86_64; rv:997.0) Gecko/20100101 Firefox/997.0";
        for (var path : new String[]{"/", "/login", "/site-ui/common.js"}) {
            send(htmlRequest(path).setHeader(HttpHeaders.USER_AGENT, browser).GET());
        }
        flush();
        var today = LocalDate.now(storageTimeZone.zone());
        var kept = stats.addresses(Sha256.hex(browser), today, 10);
        assertThat(kept).hasSize(1);
        assertThat(kept.getFirst().requests()).as("not the static file").isEqualTo(2);
        send(htmlRequest("/").setHeader(HttpHeaders.USER_AGENT, browser).GET());
        flush();
        assertThat(stats.total(Sha256.hex(browser), today)).isEqualTo(new UserAgentIpStatRepository.Total(1, 3, 0));
    }

    @Test
    void daysPastTheRetentionPeriodAreDeleted() {
        var today = LocalDate.now(storageTimeZone.zone());
        var hash = Sha256.hex("agentip-old");
        for (int days : new int[]{91, 89}) {
            stats.save(new UserAgentIpStat(today.minusDays(days), hash, "198.19.39.1", 1, 0, Instant.now(), Instant.now()));
        }
        addresses.removeOldDays();
        assertThat(stats.total(hash, today.minusDays(400)).requests()).isEqualTo(1);
    }

    private String page(String userAgent) {
        return "/admin/agent-stats/" + jdbcTemplate.queryForObject("SELECT MAX(id) FROM user_agent_daily_stats WHERE user_agent = ?",
                Long.class, userAgent);
    }

    private HttpResponse<String> open(Long id, String username) throws Exception {
        return send(withCsrf(request("/api/admin/ip-activity/agent-ips/" + id + "/personal", username, PASSWORD)
                .POST(HttpRequest.BodyPublishers.noBody()), username, PASSWORD));
    }

    private HttpResponse<String> get(String path, String username) throws Exception {
        return send(request(path, username, PASSWORD).setHeader("Accept", "text/html").GET());
    }

    private String html(String path, String username) throws Exception {
        var response = get(path, username);
        assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(200);
        return response.body();
    }
}
