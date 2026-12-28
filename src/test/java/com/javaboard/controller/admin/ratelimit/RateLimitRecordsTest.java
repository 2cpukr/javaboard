package com.javaboard.controller.admin.ratelimit;

import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.domain.member.User;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.system.AdminAlertRepository;
import com.javaboard.security.WebRateLimit;
import com.javaboard.service.message.BlockRules;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.ratelimit.RefusedRequests;
import com.javaboard.service.ratelimit.RequestSender;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.JobRuns;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Throttling records (스로틀링 기록, apart from the security log) with an alert to administrators the first time an
 * address goes over and then at most once per the minutes set, and the 정기 작업 결과 screen. Usernames start "rlog-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RateLimitRecordsTest extends WebIntegrationTest {

    private static final String PASSWORD = "Rlog!pass1";
    private static final String ADMIN = "rlog-admin";
    private static final Duration FIVE_MINUTES = Duration.ofMinutes(5);

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private RateLimitLogRepository logs;
    @Autowired
    private NewTransaction transaction;
    @Autowired
    private SettingCache settings;
    private RateLimitRecorder recorder;
    @Autowired
    private RefusedRequests refusals;
    @Autowired
    private AdminAlertRepository alerts;
    @Autowired
    private AdminAlerts adminAlerts;
    @Autowired
    private ModuleLogRouter modules;
    @Autowired
    private JobRuns runs;
    @Autowired
    private List<AppliedLimits> limits;
    @Autowired
    private SiteSettingRegistry registry;

    @BeforeAll
    void seed() {
        // The settings the screen links to are only a super administrator's.
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
    }

    /** Its own recorder and no alerts of other tests: an alert is per limit, not per address. */
    @BeforeEach
    void noAlertsYet() {
        jdbcTemplate.update("DELETE FROM admin_alerts WHERE kind = ?", RateLimitRecorder.ALERT_KIND);
        recorder = new RateLimitRecorder(logs, transaction, adminAlerts, settings, modules, refusals);
    }

    @AfterEach
    void defaultMinutes() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '10' WHERE setting_key = ?",
                RateLimitRecorder.ALERT_MINUTES_KEY);
    }

    @Test
    void goingOverIsRecordedApartFromTheSecurityLogAndAlertsOnceInTheWindow() throws Exception {
        long securityBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs", Long.class);
        recorder.wentOver(RateLimitArea.MCP, "198.51.100.7", null, FIVE_MINUTES);
        recorder.wentOver(RateLimitArea.APP, "198.51.100.7", null, FIVE_MINUTES);

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rate_limit_logs WHERE ip_address = '198.51.100.7'",
                Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs", Long.class)).isEqualTo(securityBefore);
        // Told at once, and not again within 10 minutes: the second is only counted for the next alert. Not who it was:
        // the address and the member are in the record, which is kept for a set time.
        recorder.wentOver(RateLimitArea.MCP, "198.51.100.8", null, FIVE_MINUTES);
        var alert = alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "area:MCP")
                .orElseThrow();
        assertThat(alert.getOccurrences()).isEqualTo(1);
        assertThat(alert.getTitle()).isEqualTo("MCP로 너무 많이 요청한 IP를 5분 동안 막았습니다");
        assertThat(alert.getMessage()).contains("저절로 풀리니 지금 할 일은 없습니다.").doesNotContain("198.51.100");

        var page = html("/admin/rate-limits");
        assertThat(page).contains("<h1 class=\"admin-title\">스로틀링</h1>", "무엇을 확인", "198.51.100.*", "너무 많은 요청 (MCP)", "너무 많은 요청 (앱)")
                .doesNotContain("198.51.100.7");
        assertThat(html("/admin/rate-limits?ip=198.51.100.7")).contains("198.51.100.7 기록", "class=\"record-total\">2<");
        var record = jdbcTemplate.queryForObject("SELECT MIN(id) FROM rate_limit_logs WHERE ip_address = '198.51.100.7'", Long.class);
        assertThat(html("/admin/rate-limits?same=" + record)).as("the records of the same address, which stays masked")
                .contains("198.51.100.* 기록", "class=\"record-total\">2<").doesNotContain("198.51.100.7");
    }

    @Test
    void theLimitsInForceAreShownWithTheirValuesAndWhereToChangeThem() throws Exception {
        setting(WebRateLimit.ALL_KEY, "1분 1200");
        setting(WebRateLimit.BLOCK_KEY, "7");
        setting(BlockRules.ENABLED_KEY, "true");
        try {
            var page = html("/admin/rate-limits");
            assertThat(page).satisfies(inOrder("IP 차단 →", "모든 기록", "지금 적용 중인 스로틀링", "모든 요청(사진 같은 파일과 관리자 화면은 빼고)", "1분 1,200번",
                    "7분 동안 사이트 요청 거절", ">없는 주소</th>", ">너무 많은 요청 (앱)</th>", ">너무 많은 요청 (MCP)</th>", ">보안 실패</th>", ">로그인 실패</th>",
                    "기능마다 따로 걸리는 제한", ">로그인</th>", ">회원가입</th>", ">글 쓰기</th>", ">댓글 쓰기</th>", ">쪽지</th>",
                    "24시간 100통", ">첨부</th>", "하루 100개", "하루 200MB", ">신고</th>", ">회원 차단</th>", ">상담 문의</th>",
                    ">메일</th>", "하루 5번", "비밀번호 재설정 메일", "하루 10번", "AI 앱 등록", "1시간 20번", "코드에 정해짐"));
            // Each link opens the settings screen at the group's tab.
            assertThat(page).contains("/admin/settings#tab-" + groupOf(WebRateLimit.ALL_KEY) + "\"",
                    "/admin/settings#tab-" + groupOf("message.daily_send_limit") + "\"");
        } finally {
            setting(WebRateLimit.ALL_KEY, "");
            setting(WebRateLimit.BLOCK_KEY, "5");
        }
        setting(BlockRules.ENABLED_KEY, "false");
        try {
            assertThat(html("/admin/rate-limits")).contains("제한 없음").doesNotContain("1분 1,200번", ">회원 차단</th>");
        } finally {
            setting(BlockRules.ENABLED_KEY, "true");
        }
    }

    /** What an administrator needs to decide: what sends the requests, how often it came back, and whether it goes on. */
    @Test
    void aRecordTellsWhatSentItHowManyWereRefusedAndUntilWhen() throws Exception {
        recorder.wentOver(RateLimitArea.WEB, "192.0.2.61", null, FIVE_MINUTES);
        recorder.refused(RateLimitArea.WEB, "192.0.2.61", null, new RequestSender("Mozilla/5.0 (Windows NT 10.0) Chrome/140.0 Safari/537.36", "/boards/free"));
        recorder.refused(RateLimitArea.WEB_NOT_FOUND, "192.0.2.61", null, new RequestSender("Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) Version/17.0 Safari/605.1.15", "/boards/free"));
        recorder.refused(RateLimitArea.WEB, "192.0.2.62", null, new RequestSender("curl/8.5.0", "/boards/free"));
        recorder.wentOver(RateLimitArea.SIGN_IN, "192.0.2.61", null, FIVE_MINUTES);
        recorder.wentOver(RateLimitArea.WEB, "192.0.2.61", null, Duration.ZERO);

        // Opening the screen writes what is counted; an address with no record is not counted.
        assertThat(html("/admin/rate-limits?ip=192.0.2.61")).satisfies(inOrder("막지 않음", "로그인 실패", "로그인만 막음",
                "막는 중", "에 풀림")).contains("브라우저 여러 가지", "회사·학교", "24시간 동안 3번");
        assertThat(jdbcTemplate.queryForList("SELECT refused_count FROM rate_limit_logs WHERE ip_address LIKE '192.0.2.6%' ORDER BY id",
                Long.class)).containsExactly(2L, 0L, 0L);
    }

    @Test
    void recordsAreFoundByAMaskedAddressTheLimitAndTheDay() throws Exception {
        recorder.wentOver(RateLimitArea.APP, "198.18.2.71", null, FIVE_MINUTES);
        recorder.wentOver(RateLimitArea.MCP, "198.18.2.72", null, FIVE_MINUTES);
        recorder.wentOver(RateLimitArea.APP, "198.18.20.73", null, FIVE_MINUTES);
        assertThat(total("?ip=198.18.2.*&area=APP")).isEqualTo(1);
        assertThat(total("?ip=198.18.2.*&area=MCP")).isEqualTo(1);
        assertThat(total("?ip=198.18.20.*")).isEqualTo(1);
        assertThat(total("?ip=198.18.20.*&to=2020-01-01")).isZero();
        assertThat(total("?ip=198.18.20.*&from=2020-01-01")).isEqualTo(1);
        assertThat(html("/admin/rate-limits?area=NOPE")).as("an unknown limit is all").contains("모든 기록");
        // The address of a record is shown masked in the box; sending it back still means that record's address.
        var record = jdbcTemplate.queryForObject("SELECT id FROM rate_limit_logs WHERE ip_address = '198.18.2.71'", Long.class);
        assertThat(total("?ip=198.18.2.*&same=" + record)).isEqualTo(1);
    }

    /** User decision 2026-12-28: a line of a limit without its check is recorded, not told of. */
    @Test
    void aLineWithoutItsCheckIsRecordedButNotToldOf() {
        recorder.wentOver(RateLimitArea.APP, "192.0.2.91", null, FIVE_MINUTES, false);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rate_limit_logs WHERE ip_address = '192.0.2.91'",
                Integer.class)).isEqualTo(1);
        var alert = alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "area:APP");
        assertThat(alert).isEmpty();
        recorder.wentOver(RateLimitArea.APP, "192.0.2.92", null, FIVE_MINUTES, true);
        assertThat(alertOf("APP")).as("told at once: the one before did not use up the alert").isPositive();
    }

    /** "스로틀링 보기" of an alert shows what caused it, not every record; the address stays out of the address bar. */
    @Test
    void anAlertOpensTheRecordsThatCausedIt() throws Exception {
        // Not the records other tests left within the time of these alerts.
        jdbcTemplate.update("UPDATE rate_limit_logs SET created_at = ?",
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(3))));
        recorder.wentOver(RateLimitArea.APP, "192.0.2.81", null, FIVE_MINUTES);
        recorder.wentOver(RateLimitArea.MCP, "192.0.2.82", null, FIVE_MINUTES);
        recorder.wentOver(RateLimitArea.MCP, "192.0.2.82", null, FIVE_MINUTES);
        var app = alertOf("APP");
        assertThat(html("/admin/system-status")).contains("/admin/rate-limits?alert=" + app).doesNotContain("192.0.2.81");

        var one = html("/admin/rate-limits?alert=" + app);
        assertThat(one).contains("id=\"from-alert\"", "앱에서 너무 많이 요청한 IP를 5분 동안 막았습니다", "192.0.2.* 기록",
                "value=\"192.0.2.*\"", "모든 기록 보기", "class=\"record-total\">1<").doesNotContain("192.0.2.81");

        // Several addresses since the last alert: all of that alert's, nothing of another limit.
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key = ?", RateLimitRecorder.ALERT_MINUTES_KEY);
        recorder.wentOver(RateLimitArea.APP, "192.0.2.83", null, FIVE_MINUTES);
        assertThat(html("/admin/rate-limits?alert=" + app)).contains("의 기록만 보입니다.", "class=\"record-total\">2<");

        // One that is no throttling alert, or gone, shows everything.
        adminAlerts.raise(AdminAlerts.JOB_MISSED, "rlog.other", "rlog 다른 알림", "x");
        var other = jdbcTemplate.queryForObject("SELECT id FROM admin_alerts WHERE title = 'rlog 다른 알림'", Long.class);
        for (var id : new long[]{other, 0}) {
            assertThat(html("/admin/rate-limits?alert=" + id)).contains("모든 기록").doesNotContain("from-alert", "rlog 다른 알림");
        }
    }

    private Long alertOf(String area) {
        return alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "area:" + area).orElseThrow().getId();
    }

    private int total(String query) throws Exception {
        var page = html("/admin/rate-limits" + query);
        var at = page.indexOf("class=\"record-total\">") + "class=\"record-total\">".length();
        return Integer.parseInt(page.substring(at, page.indexOf('<', at)).replace(",", ""));
    }

    /** Every setting that holds a limit of this kind is on the screen, so a new one is not forgotten. */
    @Test
    void everyRequestLimitSettingIsShown() {
        var shown = limits.stream().flatMap(owner -> owner.appliedLimits().stream()).map(AppliedLimit::settingKey).toList();
        var rules = registry.all().stream().map(SiteSettingDefinition::key)
                .filter(key -> key.endsWith("_limits"))
                // Shown only while there is a new member period (off in tests).
                .filter(key -> !key.contains("new_member")).toList();
        assertThat(shown).containsAll(rules);
    }

    private void setting(String key, String value) {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key);
    }

    private Long groupOf(String key) {
        return jdbcTemplate.queryForObject("SELECT group_id FROM site_settings WHERE setting_key = ?", Long.class, key);
    }

    @Test
    void withNoWaitEveryTimeIsAlertedWithTheCountSince() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key = ?",
                RateLimitRecorder.ALERT_MINUTES_KEY);
        recorder.wentOver(RateLimitArea.SECURITY_LOG, "198.51.100.9", null, FIVE_MINUTES);
        recorder.wentOver(RateLimitArea.SECURITY_LOG, "198.51.100.9", null, FIVE_MINUTES);
        var alert = alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "area:SECURITY_LOG")
                .orElseThrow();
        assertThat(alert.getOccurrences()).isEqualTo(2);
        assertThat(alert.getMessage()).startsWith("IP 1개, 24시간 동안 2번째. ");
    }

    @Test
    void jobResultsShowRunsFailuresAndJobsThatDidNotRun() throws Exception {
        var now = Instant.now();
        runs.record("RlogJob.ok", "rlog 잘 돈 작업", now.minusSeconds(5), now, true, null);
        runs.record("RlogJob.bad", "rlog 실패한 작업", now.minusSeconds(3), now, false, "IllegalStateException: 꽉 참");
        adminAlerts.raise(AdminAlerts.JOB_MISSED, "RlogJob.missed", "rlog 안 돈 작업", "15일에 안 돌아 16일에 돌았습니다");

        assertThat(html("/admin/job-runs")).contains("정기 작업 결과", "rlog 잘 돈 작업", "rlog 실패한 작업", "꽉 참", "성공");
        assertThat(html("/admin/job-runs?view=failed")).contains("rlog 실패한 작업").doesNotContain("rlog 잘 돈 작업");
        assertThat(html("/admin/job-runs?view=missed")).contains("rlog 안 돈 작업", "16일에 돌았습니다", "확인 안 함")
                .doesNotContain("rlog 잘 돈 작업");
    }

    private String html(String path) throws Exception {
        var response = send(request(path, ADMIN, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }
}
