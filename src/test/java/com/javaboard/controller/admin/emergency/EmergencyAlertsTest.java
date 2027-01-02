package com.javaboard.controller.admin.emergency;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.emergency.EmergencyRecipient;
import com.javaboard.domain.member.User;
import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.system.AdminAlert;
import com.javaboard.repository.emergency.EmergencyAlertSendRepository;
import com.javaboard.repository.emergency.EmergencyRecipientRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.ratelimit.RateLimitLogRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.repository.system.AdminAlertRepository;
import com.javaboard.service.emergency.EmergencyAlertAdminService;
import com.javaboard.service.emergency.EmergencyAlerts;
import com.javaboard.service.emergency.JobFailureAlert;
import com.javaboard.service.emergency.OperationsAlert;
import com.javaboard.service.member.PersonalViewPace;
import com.javaboard.service.system.DiskSpaceCheck;
import com.javaboard.service.emergency.SecurityAlert;
import com.javaboard.service.emergency.ServerErrorAlert;
import com.javaboard.service.errorlog.ServerErrorAlerts;
import com.javaboard.service.emergency.RateLimitBurstAlert;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.UrgentNotice;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.system.ErrorPlace;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WebIntegrationTest;
import com.javaboard.support.WithRecordedMail;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 긴급 알림: the super administrator keeps the recipients and the kinds each gets (audited without the address),
 * sends a test mail, and alerts go out once per event to the recipients of their kind: a failed scheduled job, and request
 * limits gone over as often as a rule says, a server error (the same one only when it is news). Usernames start "emergency-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class EmergencyAlertsTest extends WebIntegrationTest {

    private static final String PASSWORD = "Emergency!pass1";
    private static final String API = "/api/admin/emergency-alerts";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private EmergencyRecipientRepository recipients;
    @Autowired
    private EmergencyAlertSendRepository sends;
    @Autowired
    private RateLimitLogRepository rateLimitLogs;
    @Autowired
    private AdminAlerts adminAlerts;
    @Autowired
    private RateLimitBurstAlert burst;
    @Autowired
    private ServerErrorAlerts serverErrors;

    @Autowired
    private EmergencyAlertAdminService alertAdmin;
    @Autowired
    private AdminAlertRepository alertRows;
    @Autowired
    private EmergencyAlerts emergencyAlerts;
    @Autowired
    private ApplicationEventPublisher events;

    /** What was mailed: the address, the subject and the text. */
    private static List<String> messages() {
        return RecordingMail.SENT.stream().map(mail -> "to " + mail.getTo()[0] + ": " + mail.getSubject() + "\n" + mail.getText()).toList();
    }

    @BeforeAll
    void seed() {
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("emergency-super", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("emergency-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    /** The mails of the other test classes of this context are counted one by one. */
    @AfterAll
    void leaveNobody() {
        recipients.deleteAll();
    }

    @BeforeEach
    void clean() {
        recipients.deleteAll();
        sends.deleteAll();
        rateLimitLogs.deleteAll();
        RecordingMail.clear();
    }

    @Test
    void theSuperAdministratorKeepsRecipientsAndTestsThem() throws Exception {
        var wrong = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"email\":\"operator\",\"kinds\":[]}");
        assertThat(wrong.statusCode()).isEqualTo(400);
        var unknown = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"email\":\"operator@example.test\",\"kinds\":[\"NOPE\"]}");
        assertThat(unknown.statusCode()).isEqualTo(400);

        var created = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"email\":\" Operator@example.test \",\"kinds\":[\"" + RateLimitBurstAlert.ID + "\",\"" + JobFailureAlert.ID + "\"]}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var recipient = recipients.findAllByOrderByIdAsc().getFirst();
        assertThat(recipient.getEmail()).isEqualTo("operator@example.test");
        assertThat(recipient.kinds()).containsExactly(JobFailureAlert.ID, RateLimitBurstAlert.ID);
        var audit = lastAudit(AuditAction.EMERGENCY_RECIPIENT_CREATE.name());
        assertThat(audit).containsEntry("target_id", String.valueOf(recipient.getId()));
        assertThat(audit.values().toString()).doesNotContain("operator@");

        var twice = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"email\":\"OPERATOR@example.test\",\"kinds\":[]}");
        assertThat(twice.statusCode()).isEqualTo(409);

        var page = html("/admin/emergency-alerts", "emergency-super");
        assertThat(page).contains("긴급 알림", "operator@example.test", "정기 작업 실패", "스로틀링 급증", "1분 5");
        assertThat(page).doesNotContain("id=\"mail-missing\"");
        // How to set it up, in the manual: there when mail is set up too, and its heading exists.
        assertThat(page).contains("https://2cpukr.github.io/javaboard/admins.html#긴급-알림-켜기");
        assertThat(Files.readString(Path.of("manual/admins.md"))).contains("\n### 긴급 알림 켜기\n");

        var test = sendJson("POST", API + "/recipients/" + recipient.getId() + "/test", "emergency-super", PASSWORD, "");
        assertThat(test.statusCode()).as(test.body()).isEqualTo(200);
        assertThat(test.body()).contains("\"sent\":true");
        assertThat(messages()).singleElement().asString()
                .startsWith("to operator@example.test: [").contains("] 긴급 알림: 시험 발송\n", "이 메일이 보이면");
        assertThat(lastAudit(AuditAction.EMERGENCY_TEST.name()).get("detail").toString()).contains("sent=true");

        var updated = sendJson("PUT", API + "/recipients/" + recipient.getId(), "emergency-super", PASSWORD,
                "{\"email\":\"other@example.test\",\"kinds\":[\"" + JobFailureAlert.ID + "\"]}");
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        // One test every 5 seconds: at once it is refused; then the gap is moved back 5 seconds instead of waiting.
        var tooSoon = sendJson("POST", API + "/recipients/" + recipient.getId() + "/test", "emergency-super", PASSWORD, "");
        assertThat(tooSoon.statusCode()).isEqualTo(429);
        assertThat(tooSoon.body()).contains("시험 발송은 5초에 한 번 할 수 있습니다.");
        @SuppressWarnings("unchecked")
        var lastTest = (AtomicReference<Instant>) ReflectionTestUtils.getField(alertAdmin, "lastTest");
        lastTest.set(lastTest.get().minusSeconds(5));
        RecordingMail.FAILING.add("localhost");
        var failed = sendJson("POST", API + "/recipients/" + recipient.getId() + "/test", "emergency-super", PASSWORD, "");
        assertThat(failed.body()).contains("\"sent\":false", "localhost");

        assertThat(sendJson("DELETE", API + "/recipients/" + recipient.getId(), "emergency-super", PASSWORD, "").statusCode())
                .isEqualTo(204);
        assertThat(recipients.count()).isZero();
    }

    @Test
    void otherAdministratorsCannotUseIt() throws Exception {
        var refused = sendJson("POST", API + "/recipients", "emergency-admin", PASSWORD,
                "{\"email\":\"operator@example.test\",\"kinds\":[]}");
        assertThat(refused.statusCode()).isEqualTo(403);
    }

    @Test
    void aFailedJobIsSentOnceToTheRecipientsWhoChoseIt() {
        recipients.save(new EmergencyRecipient("r111@example.test", List.of(JobFailureAlert.ID)));
        recipients.save(new EmergencyRecipient("r222@example.test", List.of(RateLimitBurstAlert.ID)));

        adminAlerts.raise(AdminAlerts.JOB_FAILED, "Test.job", "예약 작업 실패: 시험 작업", "IllegalStateException at Test.job:1");
        adminAlerts.raise(AdminAlerts.JOB_FAILED, "Test.job", "예약 작업 실패: 시험 작업", "또 실패");
        adminAlerts.raise("TEST", "test:other", "다른 알림", null);

        assertThat(messages()).singleElement().asString()
                .contains("to r111@example.test: ", "긴급 알림: 예약 작업 실패: 시험 작업", "Test.job:1");
        assertThat(sends.findAll()).singleElement().satisfies(send -> {
            assertThat(send.getKind()).isEqualTo(JobFailureAlert.ID);
            assertThat(send.getRecipients()).isEqualTo(1);
            assertThat(send.getFailures()).isZero();
        });
    }

    @Test
    void anAdministratorOverTheMemberInfoLimitIsASecurityAlert() {
        recipients.save(new EmergencyRecipient("r111@example.test", List.of(JobFailureAlert.ID)));
        recipients.save(new EmergencyRecipient("r222@example.test", List.of(SecurityAlert.ID)));
        adminAlerts.raise(PersonalViewPace.KIND, "hour:0", "개인정보 보기 한도 넘음 (emergency-admin)", "개인정보 보기가 막혔습니다.");
        assertThat(messages()).singleElement().asString().contains("to r222@example.test: ", "한도 넘음 (emergency-admin)");
    }

    /** The mail screen saves six settings at once: one alert, with what each was and is. */
    @Test
    void aSettingOnlySuperAdministratorsChangeIsToldWhicheverScreenSavesIt() throws Exception {
        recipients.save(new EmergencyRecipient("r111@example.test", List.of(JobFailureAlert.ID)));
        recipients.save(new EmergencyRecipient("r222@example.test", List.of(SecurityAlert.ID)));
        try {
            assertThat(mailServer("smtp.emergency.example", 465)).isEqualTo(204);
            assertThat(RecordingMail.SERVERS).as("through the server set before").singleElement()
                    .satisfies(server -> assertThat(server.host()).isEqualTo("localhost"));
            assertThat(messages()).singleElement().asString().contains("to r222@example.test: ",
                    "중요한 설정 바뀜 (emergency-super)", "메일(SMTP) 서버 주소 (mail.host): localhost → smtp.emergency.example",
                    "(mail.port): 0 → 465").doesNotContain("mail.from");

            RecordingMail.clear();
            assertThat(mailServer("smtp.emergency.example", 465)).isEqualTo(204);
            assertThat(mailServer("not a host", 465)).isEqualTo(400);
            assertThat(messages()).as("nothing changed").isEmpty();

            RecordingMail.clear();
            RecordingMail.FAILING.add("smtp.emergency.example");
            assertThat(mailServer("localhost", 0)).isEqualTo(204);
            assertThat(RecordingMail.SERVERS).as("the old one does not take it").singleElement()
                    .satisfies(server -> assertThat(server.host()).isEqualTo("localhost"));
        } finally {
            mailServer("localhost", 0);
        }
        RecordingMail.clear();

        assertThat(setting("alert.sign_in_failures", "0")).isEqualTo(200);
        assertThat(setting("alert.sign_in_failures", "100")).isEqualTo(200);
        assertThat(messages()).hasSize(2).first().asString().contains("(alert.sign_in_failures): 100 → 0");

        RecordingMail.clear();
        var footer = jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'footer.text'", String.class);
        assertThat(setting("footer.text", "긴급 알림 시험")).isEqualTo(200);
        assertThat(setting("footer.text", footer)).isEqualTo(200);
        assertThat(messages()).as("open to other administrators").isEmpty();
    }

    /** Whoever takes the recipients off first is still told of, to those taken off. */
    @Test
    void takingARecipientOffIsToldToThatRecipient() throws Exception {
        var kept = recipients.save(new EmergencyRecipient("r222@example.test", List.of(SecurityAlert.ID)));
        var path = API + "/recipients/" + kept.getId();

        assertThat(sendJson("PUT", path, "emergency-super", PASSWORD, """
                {"email":"r222@example.test","kinds":["SECURITY"]}""").statusCode()).isEqualTo(200);
        assertThat(messages()).as("nothing changed").isEmpty();

        assertThat(sendJson("PUT", path, "emergency-super", PASSWORD, """
                {"email":"r555@example.test","kinds":[]}""").statusCode()).isEqualTo(200);
        assertThat(messages()).singleElement().asString().contains("to r222@example.test: ",
                "받는 사람 고침: r222@example.test → r555@example.test, 받을 알림: 없음");

        var again = recipients.save(new EmergencyRecipient("r666@example.test", List.of(SecurityAlert.ID)));
        RecordingMail.clear();
        assertThat(sendJson("DELETE", API + "/recipients/" + again.getId(), "emergency-super", PASSWORD, "").statusCode())
                .isEqualTo(204);
        assertThat(messages()).singleElement().asString().contains("to r666@example.test: ", "받는 사람 지움: r666@example.test");
    }

    private int mailServer(String host, int port) throws Exception {
        return sendJson("PUT", "/api/admin/mail/server", "emergency-super", PASSWORD, """
                {"host":"%s","port":%d,"username":"","security":"","from":"%s","siteUrl":"%s"}""".formatted(host, port,
                RecordingMail.TEST_SERVER.get(MailSettings.FROM_KEY), RecordingMail.TEST_SERVER.get(MailSettings.SITE_URL_KEY))).statusCode();
    }

    private int setting(String key, String value) throws Exception {
        return sendJson("PUT", "/api/admin/settings", "emergency-super", PASSWORD, """
                {"settingKey":"%s","settingValue":"%s"}""".formatted(key, value)).statusCode();
    }

    @Test
    void anAlertNobodyConfirmedIsToldAgainWhenItComesBackOrGoesOnForAnotherDay() {
        recipients.save(new EmergencyRecipient("r111@example.test", List.of(JobFailureAlert.ID)));
        raiseJob("다시 생긴 실패");
        raiseJob("바로 또");
        assertThat(messages()).hasSize(1);

        // Quiet for two hours, then again.
        happened(Duration.ofHours(3), Duration.ofHours(2));
        raiseJob("조용하다 다시");
        raiseJob("바로 또");
        assertThat(messages()).hasSize(2).last().asString().contains("조용하다 다시");

        // Going on without a pause: once a day.
        happened(Duration.ofHours(23), Duration.ofHours(1));
        raiseJob("하루가 안 됨");
        happened(Duration.ofHours(25), Duration.ofMinutes(90));
        raiseJob("하루 넘게 이어짐");
        raiseJob("바로 또");
        assertThat(messages()).hasSize(3).last().asString().contains("하루 넘게 이어짐");
    }

    /** As if the open alert had first and last happened that long ago. */
    private void happened(Duration first, Duration last) {
        var alert = alertRows.findFirstByKindAndAlertKeyAndConfirmedAtIsNull(AdminAlerts.JOB_FAILED, "Test.again").orElseThrow();
        jdbcTemplate.update("DELETE FROM admin_alerts WHERE id = ?", alert.getId());
        var older = new AdminAlert(alert.getKind(), alert.getAlertKey(), alert.getTitle(), null, Instant.now().minus(first));
        ReflectionTestUtils.setField(older, "lastAt", Instant.now().minus(last));
        alertRows.save(older);
    }

    private void raiseJob(String message) {
        adminAlerts.raise(AdminAlerts.JOB_FAILED, "Test.again", "예약 작업 실패: 이어지는 작업", message);
    }

    @Test
    void aServerErrorIsSentWithoutItsMessageOnlyWhenItIsNews() {
        recipients.save(new EmergencyRecipient("r333@example.test", List.of(ServerErrorAlert.ID)));
        var error = new IllegalStateException("회원 someone@example.com 처리 실패");

        serverErrors.raise(error, 500, "GET", "/boards/emergency");
        serverErrors.raise(error, 500, "GET", "/boards/emergency");
        // Ten minutes later it still goes on.
        adminAlerts.raise(ServerErrorAlerts.KIND, ErrorPlace.of(error), "서버 오류: IllegalStateException", null);

        assertThat(messages()).singleElement().asString()
                .contains("to r333@example.test: ", "긴급 알림: 서버 오류: IllegalStateException", "500 GET /boards/emergency")
                .doesNotContain("someone@example.com");
        assertThat(alertRows.findByConfirmedAtIsNullOrderByLastAtDesc()).anySatisfy(alert -> {
            assertThat(alert.getKind()).isEqualTo(ServerErrorAlerts.KIND);
            assertThat(alert.getOccurrences()).isEqualTo(2);
        });
    }

    @Test
    void operationWarningsAreSentWhenTheirAlertOpens() {
        recipients.save(new EmergencyRecipient("r444@example.test", List.of(OperationsAlert.ID)));

        adminAlerts.raise(DiskSpaceCheck.KIND, "disk:/emergency-test", "디스크 공간 부족", "남은 공간 1GB");
        adminAlerts.raise(DiskSpaceCheck.KIND, "disk:/emergency-test", "디스크 공간 부족", "남은 공간 1GB");

        assertThat(messages()).singleElement().asString().contains("to r444@example.test: ", "긴급 알림: 디스크 공간 부족");
    }

    @Test
    void aDatabaseInTroubleIsToldToTheRecipientsReadBefore() {
        recipients.save(new EmergencyRecipient("r444@example.test", List.of(OperationsAlert.ID)));
        recipients.save(new EmergencyRecipient("r111@example.test", List.of(JobFailureAlert.ID)));
        emergencyAlerts.remember();
        // As if the database were gone: what is there now is not read.
        recipients.deleteAll();

        events.publishEvent(new UrgentNotice("DB 응답 없음", "DB 서버를 확인하세요."));

        assertThat(messages()).singleElement().asString()
                .contains("to r444@example.test: ", "긴급 알림: DB 응답 없음", "DB 서버를 확인하세요.");
        assertThat(sends.count()).isZero();
    }

    /** Nobody is told and nothing is recorded while mail is off; the screen says where to set it. */
    @Test
    void withoutMailNothingIsSentAndTheScreenSaysSo() throws Exception {
        recipients.save(new EmergencyRecipient("r111@example.test", List.of(JobFailureAlert.ID)));
        try {
            assertThat(mailServer("", 0)).isEqualTo(204);
            adminAlerts.raise(AdminAlerts.JOB_FAILED, "Test.mailOff", "예약 작업 실패: 메일 없음", null);
            assertThat(messages()).isEmpty();
            assertThat(sends.count()).isZero();
            assertThat(html("/admin/emergency-alerts", "emergency-super")).contains("id=\"mail-missing\"", "href=\"/admin/mail\"");
        } finally {
            mailServer("localhost", 0);
        }
    }

    @Test
    void throttlingIsSentWhenARuleIsMetOncePerRepeatWindow() {
        recipients.save(new EmergencyRecipient("r222@example.test", List.of(RateLimitBurstAlert.ID)));
        var now = Instant.now();
        for (int i = 0; i < 4; i++) {
            rateLimitLogs.save(new RateLimitLog(RateLimitArea.APP, "203.0.113." + i, null, Duration.ofMinutes(5), AgentKind.PROGRAM, "curl", null, null));
        }
        burst.check(now.plusSeconds(1));
        assertThat(messages()).isEmpty();

        rateLimitLogs.save(new RateLimitLog(RateLimitArea.MCP, "203.0.113.9", null, Duration.ofMinutes(5), AgentKind.PROGRAM, "curl", null, null));
        burst.check(now.plusSeconds(2));
        burst.check(now.plusSeconds(2));
        assertThat(messages()).singleElement().asString()
                .contains("to r222@example.test: ", "스로틀링 급증 (1분 안에 5회 이상)", "스로틀링 조건을 넘은 IP를 5번 막았습니다. 저절로 풀립니다.");
    }

    private String html(String path, String username) throws Exception {
        var response = send(request(path, username, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }
}
