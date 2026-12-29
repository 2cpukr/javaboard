package com.javaboard.controller.admin.system;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.system.AdminAlert;
import com.javaboard.domain.system.JobRun;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.system.AdminAlertRepository;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.poll.PollCloseNotices;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.JobRuns;
import com.javaboard.service.system.ScheduledJobWatch;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Admin alerts: raised once and counted on repeat, shown on every admin page to administrators with the system status
 * menu and listed there until one confirms it (audited). A failing scheduled job raises one. Usernames start "alert-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminAlertsTest extends WebIntegrationTest {

    private static final String PASSWORD = "Alert!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminAlerts alerts;

    @Autowired
    private AdminAlertRepository repository;

    @Autowired
    private ScheduledJobWatch failures;

    @Autowired
    private LogRetention logRetention;

    @Autowired
    private PollCloseNotices pollCloseNotices;

    @Autowired
    private JobRuns runs;

    @Autowired
    private List<AdminAlertLinkSource> sources;

    @Autowired
    private AdminMenuRegistry menus;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("alert-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("alert-super", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("alert-plain-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN));
    }

    @Test
    void aRepeatIsCountedAndAnAdministratorConfirmsIt() throws Exception {
        alerts.raise("TEST", "test:repeat", "시험 알림 반복", "처음");
        alerts.raise("TEST", "test:repeat", "시험 알림 반복", "두 번째");
        var alert = repository.findFirstByKindAndAlertKeyAndConfirmedAtIsNull("TEST", "test:repeat").orElseThrow();
        assertThat(alert.getOccurrences()).isEqualTo(2);
        assertThat(alert.getMessage()).isEqualTo("두 번째");

        var dashboard = html("/admin/dashboard", "alert-admin");
        assertThat(dashboard).contains("admin-alerts-banner", "확인하지 않은 관리자 알림이");
        assertThat(html("/admin/system-status", "alert-admin")).contains("관리자 알림", "시험 알림 반복", "두 번째");

        var confirmed = sendJson("POST", "/api/admin/system-status/alerts/" + alert.getId() + "/confirm", "alert-admin", PASSWORD, "{}");
        assertThat(confirmed.statusCode()).as(confirmed.body()).isEqualTo(204);
        assertThat(repository.findById(alert.getId()).orElseThrow().getConfirmedAt()).isNotNull();
        assertThat(lastAudit(AuditAction.ADMIN_ALERT_CONFIRM.name())).containsEntry("target_id", String.valueOf(alert.getId()));

        var again = sendJson("POST", "/api/admin/system-status/alerts/" + alert.getId() + "/confirm", "alert-admin", PASSWORD, "{}");
        assertThat(again.statusCode()).isEqualTo(404);

        alerts.raise("TEST", "test:repeat", "시험 알림 반복", "확인 뒤 다시");
        assertThat(repository.findFirstByKindAndAlertKeyAndConfirmedAtIsNull("TEST", "test:repeat").orElseThrow()
                .getOccurrences()).isEqualTo(1);
    }

    @Test
    void anAlertLinksToThePageAboutItWhileOpenAndOnceConfirmed() throws Exception {
        alerts.raise(AdminAlerts.JOB_FAILED, "test:link", "예약 작업 실패: 링크 시험", "IllegalStateException at LinkTest:1");
        alerts.raise("TEST", "test:no-link", "시험 알림 링크 없음", "볼 화면이 없는 알림");
        assertThat(row("예약 작업 실패: 링크 시험")).contains("/admin/system-status#scheduled-jobs", "예약 작업 보기", "confirm-alert");
        assertThat(row("시험 알림 링크 없음")).doesNotContain("admin-alert-link");

        var id = repository.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(AdminAlerts.JOB_FAILED, "test:link").orElseThrow().getId();
        sendJson("POST", "/api/admin/system-status/alerts/" + id + "/confirm", "alert-admin", PASSWORD, "{}");
        assertThat(row("예약 작업 실패: 링크 시험")).contains("예약 작업 보기", ">확인함<").doesNotContain("confirm-alert");
        assertThat(html("/admin/system-status", "alert-admin")).contains("id=\"scheduled-jobs\"").doesNotContain("확인할 알림이 없습니다.");
    }

    /** Each link a source declares opens for a super administrator's menus: its menu exists and its page answers. */
    @Test
    void everyDeclaredLinkOpensItsPage() throws Exception {
        var links = sources.stream().flatMap(source -> source.adminAlertLinks().stream()).toList();
        assertThat(links).extracting(AdminAlertLink::kind).contains(AdminAlerts.JOB_MISSED, "SERVER_ERROR", "RATE_LIMIT",
                "SIGN_IN_FAILURES", "MEMBER_INFO_VIEW_LIMIT", "MAIL_DAILY", "SEND_DROPPED", "TURNSTILE_DOWN", "DB_TROUBLE");
        for (var link : links) {
            menus.require(link.menu());
            html(link.path().replaceAll("#.*", "").replace(AdminAlertLink.ID, "0"), "alert-super");
        }
    }

    /** The system status screen's table row of the alert with the title. */
    private String row(String title) throws Exception {
        var page = html("/admin/system-status", "alert-admin");
        var from = page.indexOf(">" + title + "<");
        assertThat(from).as(title).isPositive();
        return page.substring(from, page.indexOf("</tr>", from));
    }

    @Test
    void onlyConfirmedAlertsAreDeletedAfterNinetyDays() {
        var now = Instant.now();
        var old = now.minus(Duration.ofDays(200));
        var expired = saved("test:expired", old, now.minus(Duration.ofDays(91)));
        var kept = saved("test:kept", old, now.minus(Duration.ofDays(89)));
        var open = saved("test:open", old, null);

        alerts.raise("TEST", "test:opens-now", "시험 알림 정리", null);

        assertThat(repository.findById(expired)).isEmpty();
        assertThat(repository.findById(kept)).isPresent();
        assertThat(repository.findById(open)).isPresent();
    }

    private Long saved(String key, Instant raised, Instant confirmed) {
        var alert = new AdminAlert("TEST", key, "시험 알림 정리", null, raised);
        if (confirmed != null) {
            alert.confirm(confirmed);
        }
        return repository.save(alert).getId();
    }

    @Test
    void administratorsWithoutTheMenuSeeNoBannerAndCannotConfirm() throws Exception {
        alerts.raise("TEST", "test:hidden", "시험 알림 숨김", null);
        assertThat(html("/admin/dashboard", "alert-plain-admin")).doesNotContain("admin-alerts-banner");
        var alert = repository.findFirstByKindAndAlertKeyAndConfirmedAtIsNull("TEST", "test:hidden").orElseThrow();
        var refused = sendJson("POST", "/api/admin/system-status/alerts/" + alert.getId() + "/confirm", "alert-plain-admin", PASSWORD, "{}");
        assertThat(refused.statusCode()).isEqualTo(403);
    }

    @Test
    void aFailingScheduledJobRaisesAnAlertNamedByItsJobLabel() throws Exception {
        var context = new ScheduledTaskObservationContext(logRetention, LogRetention.class.getMethod("removeExpired"));
        failures.onStart(context);
        context.setError(new IllegalStateException("디스크 가득"));
        failures.onStop(context);

        var alert = repository.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(AdminAlerts.JOB_FAILED,
                "LogRetention.removeExpired").orElseThrow();
        assertThat(alert.getTitle()).isEqualTo("예약 작업 실패: 보관 기간 지난 로그 파티션 지우기");
        assertThat(alert.getMessage()).startsWith("java.lang.IllegalStateException at ").doesNotContain("디스크 가득");
        var failed = runs.latest().getFirst();
        assertThat(failed.getJobKey()).isEqualTo("LogRetention.removeExpired");
        assertThat(failed.isSuccess()).isFalse();
        assertThat(failed.getMessage()).isEqualTo("IllegalStateException: 디스크 가득");
    }

    @Test
    void aCalendarJobsSuccessIsRecordedWithoutAnAlert() throws Exception {
        var before = repository.count();
        var context = new ScheduledTaskObservationContext(logRetention, LogRetention.class.getMethod("removeExpired"));
        failures.onStart(context);
        failures.onStop(context);

        var run = runs.latest().getFirst();
        assertThat(run.isSuccess()).isTrue();
        assertThat(run.getJobLabel()).isEqualTo("보관 기간 지난 로그 파티션 지우기");
        assertThat(run.getFinishedAt()).isAfterOrEqualTo(run.getStartedAt());
        assertThat(repository.count()).isEqualTo(before);
    }

    @Test
    void aJobThatRunsEveryMinuteLeavesOnlyItsFailures() throws Exception {
        var method = PollCloseNotices.class.getMethod("noticeClosed");
        var newest = runs.latest().stream().findFirst().map(JobRun::getId);
        var quiet = new ScheduledTaskObservationContext(pollCloseNotices, method);
        failures.onStart(quiet);
        failures.onStop(quiet);
        assertThat(runs.latest().stream().findFirst().map(JobRun::getId)).isEqualTo(newest);

        var broken = new ScheduledTaskObservationContext(pollCloseNotices, method);
        failures.onStart(broken);
        broken.setError(new IllegalStateException("시험 실패"));
        failures.onStop(broken);
        var failed = runs.latest().getFirst();
        assertThat(failed.getJobKey()).isEqualTo("PollCloseNotices.noticeClosed");
        assertThat(failed.isSuccess()).isFalse();
        assertThat(repository.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(AdminAlerts.JOB_FAILED,
                "PollCloseNotices.noticeClosed")).isPresent();
    }

    private String html(String path, String username) throws Exception {
        var response = send(request(path, username, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }
}
