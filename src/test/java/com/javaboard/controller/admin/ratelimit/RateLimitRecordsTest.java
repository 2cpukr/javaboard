package com.javaboard.controller.admin.ratelimit;

import com.javaboard.domain.member.User;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.system.AdminAlertRepository;
import com.javaboard.service.ratelimit.RateLimitRecorder;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.JobRuns;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;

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
    private RateLimitRecorder recorder;
    @Autowired
    private AdminAlertRepository alerts;
    @Autowired
    private AdminAlerts adminAlerts;
    @Autowired
    private JobRuns runs;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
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
        // Told at once, and not again within 10 minutes: the second time is only counted for the next alert.
        var alert = alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "ip:198.51.100.7")
                .orElseThrow();
        assertThat(alert.getOccurrences()).isEqualTo(1);
        assertThat(alert.getTitle()).isEqualTo("스로틀링 조건 초과: 198.51.100.7");
        assertThat(alert.getMessage()).startsWith("MCP 호출 한도를 넘었습니다.");

        var page = html("/admin/rate-limits");
        assertThat(page).contains("스로틀링 기록", "198.51.100.7", "MCP 호출", "앱 요청");
        assertThat(html("/admin/rate-limits?ip=198.51.100.7")).contains("198.51.100.7 기록").doesNotContain("198.51.100.8");
    }

    @Test
    void withNoWaitEveryTimeIsAlertedWithTheCountSince() {
        jdbcTemplate.update("UPDATE site_settings SET setting_value = '0' WHERE setting_key = ?",
                RateLimitRecorder.ALERT_MINUTES_KEY);
        recorder.wentOver(RateLimitArea.SECURITY_LOG, "198.51.100.9", null);
        recorder.wentOver(RateLimitArea.SECURITY_LOG, "198.51.100.9", null);
        var alert = alerts.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(RateLimitRecorder.ALERT_KIND, "ip:198.51.100.9")
                .orElseThrow();
        assertThat(alert.getOccurrences()).isEqualTo(2);
        assertThat(alert.getMessage()).startsWith("보안 실패 기록 한도를 넘었습니다");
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
