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
        recorder = new RateLimitRecorder(logs, transaction, adminAlerts, settings, modules);
    }

    @AfterEach
    void defaultMinutes() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '10' WHERE setting_key = ?",
                RateLimitRecorder.ALERT_MINUTES_KEY);
    }

    @Test
    void goingOverIsRecordedApartFromTheSecurityLogAndAlertsOnceInTheWindow() throws Exception {
        long securityBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs", Long.class);
        recorder.wentOver(RateLimitArea.MCP, "198.51.100.7", null);
        recorder.wentOver(RateLimitArea.APP, "198.51.100.7", null);

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM rate_limit_logs WHERE ip_address = '198.51.100.7'",
                Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs", Long.class)).isEqualTo(securityBefore);
        // Told at once, and not again within 10 minutes: the second is only counted for the next alert. Not who it was:
        // the address and the member are in the record, which is kept for a set time.
        recorder.wentOver(RateLimitArea.MCP, "198.51.100.8", null);
        var alert = alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "area:MCP")
                .orElseThrow();
        assertThat(alert.getOccurrences()).isEqualTo(1);
        assertThat(alert.getTitle()).isEqualTo("스로틀링 조건 초과: MCP 호출");
        assertThat(alert.getMessage()).startsWith("MCP 호출 한도를 넘은 접속이 있습니다.").doesNotContain("198.51.100");

        var page = html("/admin/rate-limits");
        assertThat(page).contains("<h1 class=\"admin-title\">스로틀링</h1>", "무엇을 확인", "198.51.100.*", "MCP 호출", "앱 요청")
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
                    "7분 동안 사이트 요청 거절", "없는 주소(404) 요청", ">앱</th>", ">MCP</th>", ">보안 실패</th>",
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
        recorder.wentOver(RateLimitArea.SECURITY_LOG, "198.51.100.9", null);
        recorder.wentOver(RateLimitArea.SECURITY_LOG, "198.51.100.9", null);
        var alert = alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "area:SECURITY_LOG")
                .orElseThrow();
        assertThat(alert.getOccurrences()).isEqualTo(2);
        assertThat(alert.getMessage()).startsWith("보안 실패 기록 한도를 넘은 접속이 있습니다");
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
