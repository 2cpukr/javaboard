package com.javaboard.controller.admin.block;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.analytics.AgentFilter;
import com.javaboard.dto.analytics.AgentStatsView;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.analytics.UserAgentCounter;
import com.javaboard.service.analytics.UserAgentListService;
import com.javaboard.service.analytics.UserAgentStatsQueryService;
import com.javaboard.service.block.RecommendedBotRules;
import com.javaboard.service.block.RobotsTxt;
import com.javaboard.service.block.UserAgentRules;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * User-Agent blocks: administrators with the menu list User-Agent parts and switch on blocking requests without one;
 * the public site answers those with 403 and an empty body, while the admin area and /robots.txt stay open. Requests
 * are counted per User-Agent and day for /admin/agent-stats and /admin/agent-search. Rules are removed after each test (the context is shared).
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BotBlockTest extends WebIntegrationTest {

    private static final String PASSWORD = "BotBlock!pass1";
    private static final String ADMIN = "botblock-admin";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserAgentCounter counter;

    @Autowired
    private UserAgentStatsQueryService agentStats;

    @Autowired
    private UserAgentListService agentList;

    @BeforeAll
    void seed() {
        siteSettings().keep(RobotsTxt.KEY);
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @AfterEach
    void unblock() throws Exception {
        assertThat(save("", false, "User-agent: *\\nDisallow: /admin/").statusCode()).isEqualTo(200);
        counter.flush();
        jdbcTemplate.update("DELETE FROM user_agent_daily_stats");
    }

    private HttpResponse<String> save(String userAgents, boolean blockEmpty, String robotsTxt) throws Exception {
        return sendJson("PUT", "/api/admin/bot-block", ADMIN, PASSWORD, """
                {"userAgents":"%s","blockEmpty":%s,"robotsTxt":"%s"}""".formatted(userAgents, blockEmpty, robotsTxt));
    }

    private long audits(String key) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM admin_audit_logs WHERE action = 'SITE_SETTING_UPDATE' "
                + "AND target_id = ?", Long.class, key);
    }

    private HttpResponse<String> visit(String path, String userAgent) throws Exception {
        return send(htmlRequest(path).setHeader(HttpHeaders.USER_AGENT, userAgent).GET());
    }

    /** A raw HTTP request without a User-Agent header (the Java client always sends one); the status line. */
    private String visitWithoutUserAgent(String path) throws Exception {
        try (var socket = new Socket("localhost", port)) {
            socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII)).readLine();
        }
    }

    @Test
    void blockedUserAgentsGetAnEmpty403OnTheSiteButNotInTheAdminArea() throws Exception {
        long rulesSaved = audits("bot_block.user_agents");
        long emptySaved = audits("bot_block.block_empty");
        var saved = save("python-requests\\n  PYTHON-requests \\n\\nEvilCrawler", false, "User-agent: *");
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(saved.body(), "$.userAgents")).isEqualTo("python-requests\nEvilCrawler");
        // Only what changed is saved (and audited).
        assertThat(audits("bot_block.user_agents")).isEqualTo(rulesSaved + 1);
        assertThat(audits("bot_block.block_empty")).isEqualTo(emptySaved);

        var blocked = visit("/", "Python-Requests/2.31.0");
        assertThat(blocked.statusCode()).isEqualTo(403);
        assertThat(blocked.body()).isEmpty();
        assertThat(blocked.headers().firstValue(HttpHeaders.CACHE_CONTROL)).hasValue("no-store");
        assertThat(visit("/login", "Mozilla/5.0 (compatible; evilcrawler/1.0)").statusCode()).isEqualTo(403);
        assertThat(visit("/", "Mozilla/5.0 (Windows NT 10.0) Firefox/133.0").statusCode()).isEqualTo(200);
        // Never the admin area or robots.txt.
        assertThat(visit("/admin/login", "python-requests/2.31.0").statusCode()).isEqualTo(200);
        var robots = visit("/robots.txt", "python-requests/2.31.0");
        assertThat(robots.statusCode()).isEqualTo(200);
        assertThat(robots.body()).startsWith("User-agent: *\n\nSitemap: ").endsWith("/sitemap.xml\n");
        assertThat(robots.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValueSatisfying(type ->
                assertThat(type).startsWith("text/plain"));
        // Nor the uptime check.
        var health = visit("/healthz", "python-requests/2.31.0");
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(health.body()).isEqualTo("ok\n");

        var page = get(adminBrowser(), "/admin/bot-block").body();
        assertThat(page).contains("python-requests", "EvilCrawler", "차단 횟수", "추천 목록 넣기",
                "data-rules=\"gptbot,");
        // The recommended list is offered only, and every rule in it is one the box accepts.
        assertThat(UserAgentRules.parse(String.join("\n", RecommendedBotRules.RULES)))
                .hasValue(RecommendedBotRules.RULES);
        assertThat(page.split("class=\"rule-row\"", -1)).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void requestsWithoutAUserAgentAreBlockedOnlyWhenSwitchedOn() throws Exception {
        assertThat(visitWithoutUserAgent("/")).contains(" 200");
        assertThat(save("", true, "User-agent: *").statusCode()).isEqualTo(200);
        assertThat(visitWithoutUserAgent("/")).contains(" 403");
        assertThat(visitWithoutUserAgent("/robots.txt")).contains(" 200");
        assertThat(visit("/", "Mozilla/5.0 Firefox/133.0").statusCode()).isEqualTo(200);
        assertThat(get(adminBrowser(), "/admin/bot-block").body()).contains(UserAgentRules.EMPTY_RULE);
    }

    @Test
    void invalidRulesAndTooLongRobotsTxtAreRefused() throws Exception {
        var tooShort = save("ab", false, "User-agent: *");
        assertThat(tooShort.statusCode()).isEqualTo(400);
        assertThat(tooShort.body()).contains(UserAgentRules.INVALID);
        var tooLong = save("x".repeat(101), false, "User-agent: *");
        assertThat(tooLong.statusCode()).isEqualTo(400);
        var robots = save("", false, "a".repeat(10_001));
        assertThat(robots.statusCode()).isEqualTo(400);
        assertThat(robots.body()).contains("robots.txt는 10,000자까지");
    }

    @Test
    void requestsAreCountedPerUserAgentAndDayForTheStatistics() throws Exception {
        var browserAgent = "Mozilla/5.0 Stats-" + UUID.randomUUID();
        var bot = "StatsBot/" + UUID.randomUUID();
        assertThat(save("StatsBot", false, "User-agent: *").statusCode()).isEqualTo(200);
        counter.flush();
        jdbcTemplate.update("DELETE FROM user_agent_daily_stats");
        visit("/", browserAgent);
        visit("/login", browserAgent);
        visit("/site-ui/common.js", browserAgent);
        visit("/", bot);
        visit("/robots.txt", bot);
        counter.flush();

        var rows = jdbcTemplate.queryForList("SELECT user_agent, request_count, blocked_count, agent_hash FROM user_agent_daily_stats "
                + "WHERE user_agent IN (?, ?) ORDER BY user_agent", browserAgent, bot);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("USER_AGENT", browserAgent).containsEntry("REQUEST_COUNT", 2L)
                .containsEntry("BLOCKED_COUNT", 0L);
        assertThat(rows.get(1)).containsEntry("USER_AGENT", bot).containsEntry("REQUEST_COUNT", 2L)
                .containsEntry("BLOCKED_COUNT", 1L);
        assertThat((String) rows.get(1).get("AGENT_HASH")).hasSize(64);

        // A second write adds to the same row.
        visit("/", browserAgent);
        counter.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT request_count FROM user_agent_daily_stats WHERE user_agent = ?",
                Long.class, browserAgent)).isEqualTo(3L);

        var page = get(adminBrowser(), "/admin/agent-search").body();
        assertThat(page).contains(browserAgent, bot, "robot-badge", "StatsBot");
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        assertThat(get(adminBrowser(), "/admin/agent-stats").body()).as("a day opens its list")
                .contains("/admin/agent-search?month=" + YearMonth.from(today) + "&amp;day=" + today).doesNotContain(browserAgent);
        assertThat(get(adminBrowser(), "/admin/agent-stats?month=2020-01").body()).contains("2020-01 일별");
        var past = get(adminBrowser(), "/admin/agent-search?month=2020-01&day=2020-01-05").body();
        assertThat(past).contains("기록된 요청이 없습니다.", "<option value=\"2020-01\" selected=\"selected\">", "<option value=\"5\" selected=\"selected\">");
    }

    @Test
    void aUserAgentOfSeveralDaysAndMonthsIsCountedOnce() {
        agentDay("2019-03-01", "a", 2);
        agentDay("2019-03-02", "a", 3);
        agentDay("2019-03-02", "b", 1);
        agentDay("2019-04-30", "a", 4);

        var march = agentStats.stats("2019-03");
        assertThat(march.days()).hasSize(31);
        assertThat(march.days().get(1)).isEqualTo(new AgentStatsView.Row("2019-03-02", 4, 0, 2));
        assertThat(march.monthTotal()).isEqualTo(new AgentStatsView.Row("2019-03", 6, 0, 2));
        assertThat(march.months()).hasSize(12).contains(new AgentStatsView.Row("2019-04", 4, 0, 1),
                new AgentStatsView.Row("2019-05", 0, 0, 0));
        assertThat(march.yearTotal()).isEqualTo(new AgentStatsView.Row("2019", 10, 0, 2));
        assertThat(agentList.list("2019-03", null, AgentFilter.ALL).count()).isEqualTo(2);
        for (var day : new String[]{"2019-03-01", "1"}) {
            assertThat(agentList.list("2019-03", day, AgentFilter.ALL).count()).as(day).isEqualTo(1);
        }
        assertThat(agentList.list("2019-02", "30", AgentFilter.ALL).day()).as("no such day: the whole month").isNull();
    }

    private void agentDay(String day, String agent, int requests) {
        jdbcTemplate.update("INSERT INTO user_agent_daily_stats (stat_date, agent_hash, user_agent, request_count, blocked_count) "
                + "VALUES (?, ?, ?, ?, 0)", Date.valueOf(day), agent.repeat(64), "Months/" + agent, requests);
    }

    @Test
    void oldDaysGoAfterTheRetentionPeriod() throws Exception {
        var zone = ZoneId.of("Asia/Seoul");
        var old = LocalDate.now(zone).minusDays(500);
        jdbcTemplate.update("INSERT INTO user_agent_daily_stats (stat_date, agent_hash, user_agent, request_count, blocked_count) "
                + "VALUES (?, ?, ?, 1, 0)", Date.valueOf(old), "a".repeat(64), "Old/1.0");
        jdbcTemplate.update("INSERT INTO user_agent_daily_stats (stat_date, agent_hash, user_agent, request_count, blocked_count) "
                + "VALUES (?, ?, ?, 1, 0)", Date.valueOf(LocalDate.now(zone).minusDays(10)), "b".repeat(64), "Recent/1.0");
        counter.removeOldDays();
        assertThat(jdbcTemplate.queryForList("SELECT user_agent FROM user_agent_daily_stats", String.class))
                .containsExactly("Recent/1.0");
        assertThat(YearMonth.from(old)).isBefore(YearMonth.now(zone));
    }

    private java.net.http.HttpClient adminBrowser() throws Exception {
        var client = browser();
        login(client, ADMIN, PASSWORD);
        return client;
    }
}
