package com.javaboard.controller.admin.analytics;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.analytics.DailyVisitStat;
import com.javaboard.domain.analytics.VisitLog;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.analytics.DailyVisitStatRepository;
import com.javaboard.repository.analytics.VisitLogRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.analytics.DailyVisitors;
import com.javaboard.support.WebIntegrationTest;
import com.javaboard.service.visitor.AppPlatform;
import com.javaboard.service.visitor.PreviewRequest;
import com.javaboard.service.visitor.SeenToday;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Daily visitors: each guest browser, phone with the app or member counts once a day on site pages and in the app (robots and admin pages never), only
 * hashed keys are stored, administrators read the statistics on /admin/visit-stats and may show today's and this
 * month's numbers in the site sidebar, and the per-visitor rows go after {@code LOG_RETENTION_DAYS}.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VisitStatsTest extends WebIntegrationTest {

    private static final String PASSWORD = "Visits!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private DailyVisitStatRepository statRepository;

    @Autowired
    private VisitLogRepository logRepository;

    @Autowired
    private DailyVisitors dailyVisitors;

    @Autowired
    private StorageTimeZone storageTimeZone;

    @Autowired
    private com.javaboard.service.analytics.DailyPeakOnline peakOnline;

    @Autowired
    private com.javaboard.service.presence.CurrentVisitors currentVisitors;

    @BeforeAll
    void seed() {
        transactionTemplate.executeWithoutResult(status -> entityManager.persist(new UserProfile(
                userRepository.save(new User("visits-member", passwordEncoder.encode(PASSWORD))), "방문회원")));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("visits-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @AfterEach
    void hideSidebar() throws Exception {
        showInSidebar(false);
    }

    private LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    /** Today's {@code [visitors, members]}. */
    private long[] todayCounts() {
        dailyVisitors.flush();
        var stat = statRepository.findById(today());
        return stat.map(s -> new long[]{s.getUniqueVisitors(), s.getLoggedInVisitors()}).orElse(new long[]{0, 0});
    }

    private HttpResponse<String> homeAs(HttpClient client, String userAgent) throws Exception {
        var page = client.send(htmlRequest("/").setHeader(HttpHeaders.USER_AGENT, userAgent).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).isEqualTo(200);
        return page;
    }

    private static String newBrowser() {
        return "Mozilla/5.0 Visits-" + UUID.randomUUID();
    }

    private HttpResponse<String> showInSidebar(boolean show) throws Exception {
        return sendJson("PUT", "/api/admin/visit-stats/sidebar", "visits-admin", PASSWORD, "{\"show\":" + show + "}");
    }

    @Test
    void eachGuestBrowserCountsOnceADayAndRobotsDoNot() throws Exception {
        var before = todayCounts();
        var browser = newBrowser();
        homeAs(browser(), browser);
        homeAs(browser(), browser);
        homeAs(browser(), newBrowser());
        homeAs(browser(), "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)");
        var after = todayCounts();
        assertThat(after[0] - before[0]).isEqualTo(2);
        assertThat(after[1] - before[1]).isZero();
        // Only the hashed key and the member link: the table has no place for an IP address, page, referrer or browser.
        assertThat(jdbcTemplate.queryForList("SELECT * FROM visit_logs")).allSatisfy(row ->
                assertThat(row.keySet()).map(column -> column.toLowerCase(java.util.Locale.ROOT))
                        .containsExactlyInAnyOrder("id", "visit_date", "visitor_key", "user_id", "created_at"));
        assertThat(jdbcTemplate.queryForList("SELECT visitor_key FROM visit_logs", String.class))
                .allSatisfy(key -> assertThat(key).matches("[0-9a-f]{64}"));
    }

    /** The home page behind an administrator's popup preview (admin/popups-ui/popup-place.js) is nobody's visit. */
    @Test
    void aPageFetchedForAPreviewCountsNobody() throws Exception {
        var before = todayCounts();
        var agent = newBrowser();
        long online = currentRows();
        var page = browser().send(htmlRequest("/").setHeader(HttpHeaders.USER_AGENT, agent)
                .header(PreviewRequest.HEADER, "1").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("id=\"site-header\"");
        assertThat(todayCounts()).isEqualTo(before);
        assertThat(currentRows()).isEqualTo(online);
        homeAs(browser(), agent);
        assertThat(todayCounts()[0]).isEqualTo(before[0] + 1);
        assertThat(currentRows()).isEqualTo(online + 1);
    }

    private long currentRows() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM current_visitors", Long.class);
    }

    @Test
    void theDaysTotalIsWrittenLaterButTheSidebarCountsItAtOnce() throws Exception {
        var written = todayCounts();
        homeAs(browser(), newBrowser());
        homeAs(browser(), newBrowser());
        // The per-visitor rows are written at once; the day's row only when the totals are written.
        var unflushed = statRepository.findById(today()).map(s -> s.getUniqueVisitors()).orElse(0L);
        assertThat(unflushed).isEqualTo(written[0]);
        showInSidebar(true);
        assertThat(dailyVisitors.sidebarCounts().orElseThrow().today()).isEqualTo(written[0] + 2);
        assertThat(todayCounts()[0]).isEqualTo(written[0] + 2);
        assertThat(dailyVisitors.sidebarCounts().orElseThrow().today()).isEqualTo(written[0] + 2);
    }

    @Test
    void aMemberCountsOnceADayAsAMemberAndAdminPagesDoNotCount() throws Exception {
        var phone = browser();
        var laptop = browser();
        loginMember(phone, "visits-member", PASSWORD);
        loginMember(laptop, "visits-member", PASSWORD);
        var before = todayCounts();
        homeAs(phone, newBrowser());
        homeAs(laptop, newBrowser());
        var after = todayCounts();
        assertThat(after[0] - before[0]).isEqualTo(1);
        assertThat(after[1] - before[1]).isEqualTo(1);
        var memberId = userRepository.findByUsername("visits-member").orElseThrow().getId();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM visit_logs WHERE user_id = ? AND visit_date = ?",
                Long.class, memberId, today())).isEqualTo(1);

        var admin = browser();
        login(admin, "visits-admin", PASSWORD);
        var beforeAdmin = todayCounts();
        assertThat(get(admin, "/admin/dashboard").statusCode()).isEqualTo(200);
        assertThat(get(admin, "/admin/visit-stats").statusCode()).isEqualTo(200);
        assertThat(todayCounts()).isEqualTo(beforeAdmin);
    }

    private HttpResponse<String> app(String method, String path, String token, String platform) throws Exception {
        var request = request(path).setHeader(HttpHeaders.USER_AGENT, "Dart/3.10 (dart:io)");
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (platform != null) {
            request.header(AppPlatform.HEADER, platform);
        }
        return HttpClient.newHttpClient().send(request.method(method, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aMemberUsingBothTheSiteAndTheAppCountsOnce() throws Exception {
        members().member("visits-both", PASSWORD, "둘다쓰는회원");
        members().member("visits-app", PASSWORD, "앱만쓰는회원");
        var web = browser();
        loginMember(web, "visits-both", PASSWORD);
        var both = appToken("visits-both", PASSWORD);
        var appOnly = appToken("visits-app", PASSWORD);
        var before = todayCounts();

        assertThat(app("GET", "/api/v1/home", both, "ios").statusCode()).isEqualTo(200);
        homeAs(web, newBrowser());
        assertThat(app("GET", "/api/v1/home", both, "android").statusCode()).isEqualTo(200);
        assertThat(todayCounts()).containsExactly(before[0] + 1, before[1] + 1);

        assertThat(app("GET", "/api/v1/me/unread", appOnly, "android").statusCode()).isEqualTo(200);
        assertThat(todayCounts()).as("a member counts with any request").containsExactly(before[0] + 2, before[1] + 2);
    }

    @Test
    void aGuestOfTheAppCountsByOpeningAScreen() throws Exception {
        jdbcTemplate.update("DELETE FROM visit_logs WHERE user_id IS NULL");
        ReflectionTestUtils.setField(dailyVisitors, "counted", new SeenToday(1000));
        var before = todayCounts();
        // What a member's app asks without saying who it is: its settings, a new token.
        app("GET", "/api/v1/app", null, "ios");
        app("POST", "/api/v1/auth/refresh", null, "ios");
        assertThat(todayCounts()).isEqualTo(before);

        app("GET", "/api/v1/home", null, "ios");
        app("GET", "/api/v1/home", null, "ios");
        app("GET", "/api/v1/home", null, "android");
        app("GET", "/api/v1/home", null, null); // not the app
        assertThat(todayCounts()).containsExactly(before[0] + 2, before[1]);
    }

    /** The app asks for several things at once when it starts. */
    @Test
    void requestsInParallelCountOneVisitorOnce() throws Exception {
        members().member("visits-many", PASSWORD, "한꺼번에회원");
        var token = appToken("visits-many", PASSWORD);
        var before = todayCounts();
        try (var pool = Executors.newFixedThreadPool(6)) {
            var answers = new ArrayList<Future<HttpResponse<String>>>();
            for (int i = 0; i < 6; i++) {
                answers.add(pool.submit(() -> app("GET", "/api/v1/home", token, "ios")));
            }
            for (var answer : answers) {
                assertThat(answer.get().statusCode()).isEqualTo(200);
            }
        }
        assertThat(todayCounts()).containsExactly(before[0] + 1, before[1] + 1);
    }

    @Test
    void theDashboardDrawsTheLastFourteenDays() throws Exception {
        var day = today().minusDays(13);
        statRepository.save(new DailyVisitStat(day, 1234L, 56L));
        statRepository.save(new DailyVisitStat(day.minusDays(1), 7777L, 0L));
        var admin = browser();
        login(admin, "visits-admin", PASSWORD);
        var body = get(admin, "/admin/dashboard").body();
        var label = "%02d-%02d".formatted(day.getMonthValue(), day.getDayOfMonth());
        assertThat(body).contains("<title>대시보드 | Javaboard</title>", "id=\"visit-chart\"",
                "<title>" + label + " 방문자 1,234명, 회원 56명</title>",
                "<td>" + label + "</td><td>1234</td><td>56</td>", "<td>오늘</td>").doesNotContain("7,777", "7777");
        assertThat(body.split("class=\"visit-day\"", -1)).hasSize(15);
    }

    @Test
    void theStatisticsPageShowsDaysAndMonthsOfTheChosenMonth() throws Exception {
        statRepository.save(new DailyVisitStat(LocalDate.of(2020, 3, 5), 7L, 2L));
        statRepository.save(new DailyVisitStat(LocalDate.of(2020, 3, 20), 3L, 0L));
        statRepository.save(new DailyVisitStat(LocalDate.of(2020, 7, 1), 1_000_000L, 1L));
        var admin = browser();
        login(admin, "visits-admin", PASSWORD);

        var page = get(admin, "/admin/visit-stats?month=2020-03");
        assertThat(page.statusCode()).isEqualTo(200);
        var body = page.body();
        assertThat(body).contains("2020-03 일별", "2020년 월별", "최대 2020-07-01 (1,000,000명)",
                "month=2020-02", "month=2020-04", "id=\"show-in-sidebar\"");
        assertThat(body.split("class=\"day-row\"", -1)).hasSize(32);
        assertThat(body.split("class=\"month-row\"", -1)).hasSize(13);
        assertThat(body).contains("<td class=\"visit-total px-4 py-2 text-right font-semibold tabular-nums text-slate-900\">10</td>",
                "<td class=\"visit-total px-4 py-2 text-right font-semibold tabular-nums text-slate-900\">1,000,010</td>");

        // This month has no "next month" link, and a month in the future shows this month.
        var current = get(admin, "/admin/visit-stats?month=2999-01").body();
        assertThat(current).contains(today().toString().substring(0, 7) + " 일별").doesNotContain("month-next");
        assertThat(current.split("class=\"day-row\"", -1)).hasSize(today().getDayOfMonth() + 1);
        // An unreadable month shows this month too.
        assertThat(get(admin, "/admin/visit-stats?month=nonsense").body()).contains(today().toString().substring(0, 7) + " 일별");
    }

    @Test
    void theDaysPeakOfCurrentVisitorsIsKeptAndShown() throws Exception {
        homeAs(browser(), newBrowser());
        long online = 0;
        for (int i = 0; i < 70 && online == 0; i++) {
            online = currentVisitors.current();
            if (online == 0) {
                Thread.sleep(100);
            }
        }
        assertThat(online).isPositive();
        peakOnline.record();
        var stat = statRepository.findById(today()).orElseThrow();
        assertThat(stat.getPeakOnline()).isGreaterThanOrEqualTo(online);
        assertThat(stat.getPeakOnlineAt()).isNotNull();
        // A lower count never lowers the day's peak.
        long peak = stat.getPeakOnline();
        Integer lowered = transactionTemplate.execute(status -> statRepository.raisePeak(today(), 1, java.time.Instant.now()));
        assertThat(lowered).isZero();
        assertThat(statRepository.findById(today()).orElseThrow().getPeakOnline()).isEqualTo(peak);

        var admin = browser();
        login(admin, "visits-admin", PASSWORD);
        assertThat(get(admin, "/admin/visit-stats").body()).contains("class=\"peak-today", "최대 동시접속 " + peak + "명");
    }

    @Test
    void eachDayShowsItsPeakAndEachMonthItsHighestDay() throws Exception {
        statRepository.save(DailyVisitStat.withPeak(LocalDate.of(2019, 4, 2), 12, java.time.Instant.parse("2019-04-02T03:00:00Z")));
        statRepository.save(DailyVisitStat.withPeak(LocalDate.of(2019, 4, 9), 30, java.time.Instant.parse("2019-04-09T03:00:00Z")));
        var admin = browser();
        login(admin, "visits-admin", PASSWORD);
        var body = get(admin, "/admin/visit-stats?month=2019-04").body();
        assertThat(body).contains("최대 동시접속");
        var footer = body.substring(body.indexOf("visit-peak-total"));
        assertThat(footer.substring(0, 300)).contains("30명", "04-09 ");
        var april = body.substring(body.indexOf("<td class=\"whitespace-nowrap px-4 py-2 tabular-nums text-slate-700\">2019-04</td>"));
        assertThat(april.substring(0, 900)).contains("30명", "04-09");
        var second = body.substring(body.indexOf(">2019-04-02<"));
        assertThat(second.substring(0, 900)).contains("12명");
    }

    @Test
    void administratorsShowTodaysAndThisMonthsVisitorsInTheSidebar() throws Exception {
        var guest = newBrowser();
        assertThat(homeAs(browser(), guest).body()).contains("현재 접속자").doesNotContain("today-visitors");
        assertThat(dailyVisitors.sidebarCounts()).isEmpty();

        var shown = showInSidebar(true);
        assertThat(shown.statusCode()).as(shown.body()).isEqualTo(200);
        assertThat(shown.body()).contains("\"show\":true");
        assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("target_id", DailyVisitors.SIDEBAR_KEY);
        var body = homeAs(browser(), guest).body();
        var counts = dailyVisitors.sidebarCounts().orElseThrow();
        assertThat(counts.today()).isPositive();
        assertThat(counts.month()).isGreaterThanOrEqualTo(counts.today());
        assertThat(body).contains("오늘 방문자", "이번 달 방문자",
                "class=\"today-visitors-count font-semibold tabular-nums text-slate-900\">%,d</strong>".formatted(counts.today()));

        assertThat(sendJson("PUT", "/api/admin/visit-stats/sidebar", "visits-admin", PASSWORD, "{}").statusCode()).isEqualTo(400);
        showInSidebar(false);
        assertThat(homeAs(browser(), guest).body()).doesNotContain("today-visitors");
    }

    @Test
    void perVisitorRowsGoAfterTheRetentionPeriodButTheTotalsStay() {
        var old = today().minusDays(40);
        var recent = today().minusDays(10);
        transactionTemplate.executeWithoutResult(status -> {
            entityManager.persist(new VisitLog(old, "d".repeat(64), null));
            entityManager.persist(new VisitLog(recent, "e".repeat(64), null));
        });
        statRepository.save(new DailyVisitStat(old, 1L, 0L));
        dailyVisitors.removeOldLogs();
        assertThat(jdbcTemplate.queryForList("SELECT visitor_key FROM visit_logs WHERE visit_date < ?", String.class, today()))
                .contains("e".repeat(64)).doesNotContain("d".repeat(64));
        assertThat(statRepository.findById(old)).isPresent();
    }
}
