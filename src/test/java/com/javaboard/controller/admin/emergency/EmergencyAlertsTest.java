package com.javaboard.controller.admin.emergency;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.emergency.TelegramRecipient;
import com.javaboard.domain.member.User;
import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.domain.system.AdminAlert;
import com.javaboard.repository.emergency.EmergencyAlertSendRepository;
import com.javaboard.repository.emergency.TelegramRecipientRepository;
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
import com.javaboard.service.emergency.ServerErrorTelegramAlert;
import com.javaboard.service.errorlog.ServerErrorAlerts;
import com.javaboard.service.emergency.RateLimitBurstAlert;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.UrgentNotice;
import com.javaboard.support.WebIntegrationTest;
import com.sun.net.httpserver.HttpServer;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 긴급 알림: the super administrator keeps Telegram recipients and the kinds each gets (audited without the chat id),
 * sends a test, and alerts go out once per event to the recipients of their kind: a failed scheduled job, and request
 * limits gone over as often as a rule says, a server error (the same one once per ten minutes). A stand-in Telegram server answers. Usernames start "emergency-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmergencyAlertsTest extends WebIntegrationTest {

    private static final String PASSWORD = "Emergency!pass1";
    private static final String API = "/api/admin/emergency-alerts";
    private static final List<String> MESSAGES = new CopyOnWriteArrayList<>();
    private static final HttpServer TELEGRAM = telegram();

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminUserRepository adminUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TelegramRecipientRepository recipients;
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

    @DynamicPropertySource
    static void telegramServer(DynamicPropertyRegistry registry) {
        registry.add("javaboard.telegram.api-url", () -> "http://127.0.0.1:" + TELEGRAM.getAddress().getPort());
        registry.add("javaboard.telegram.bot-token", () -> "test-only-token");
    }

    /** Answers sendMessage like Telegram: chat "999" does not exist. */
    private static HttpServer telegram() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                var ok = !body.contains("\"999\"");
                if (ok) {
                    MESSAGES.add(exchange.getRequestURI().getPath() + " " + body);
                }
                var answer = (ok ? "{\"ok\":true}" : "{\"ok\":false,\"error_code\":400,\"description\":\"Bad Request: chat not found\"}")
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(ok ? 200 : 400, answer.length);
                exchange.getResponseBody().write(answer);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeAll
    void seed() {
        adminUserRepository.save(new AdminUser(
                userRepository.save(new User("emergency-super", passwordEncoder.encode(PASSWORD))), AdminRole.SUPER_ADMIN));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("emergency-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @AfterAll
    void stop() {
        TELEGRAM.stop(0);
    }

    @BeforeEach
    void clean() {
        recipients.deleteAll();
        sends.deleteAll();
        rateLimitLogs.deleteAll();
        MESSAGES.clear();
    }

    @Test
    void theSuperAdministratorKeepsRecipientsAndTestsThem() throws Exception {
        var wrong = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"name\":\"운영자\",\"chatId\":\"@operator\",\"kinds\":[]}");
        assertThat(wrong.statusCode()).isEqualTo(400);
        var unknown = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"name\":\"운영자\",\"chatId\":\"123\",\"kinds\":[\"NOPE\"]}");
        assertThat(unknown.statusCode()).isEqualTo(400);

        var created = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"name\":\"운영자\",\"chatId\":\" 123456789 \",\"kinds\":[\"" + RateLimitBurstAlert.ID + "\",\"" + JobFailureAlert.ID + "\"]}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        var recipient = recipients.findAllByOrderByIdAsc().getFirst();
        assertThat(recipient.getChatId()).isEqualTo("123456789");
        assertThat(recipient.kinds()).containsExactly(JobFailureAlert.ID, RateLimitBurstAlert.ID);
        var audit = lastAudit(AuditAction.TELEGRAM_RECIPIENT_CREATE.name());
        assertThat(audit).containsEntry("target_id", String.valueOf(recipient.getId()));
        assertThat(audit.values().toString()).doesNotContain("123456789");

        var twice = sendJson("POST", API + "/recipients", "emergency-super", PASSWORD,
                "{\"name\":\"다른 사람\",\"chatId\":\"123456789\",\"kinds\":[]}");
        assertThat(twice.statusCode()).isEqualTo(409);

        var page = html("/admin/emergency-alerts", "emergency-super");
        assertThat(page).contains("긴급 알림", "운영자", "123456789", "정기 작업 실패", "스로틀링 급증", "1분 5");
        assertThat(page).doesNotContain("id=\"token-missing\"");
        // How to set it up, in the manual: there with a token too, for the chat ids, and its heading exists.
        assertThat(page).contains("https://2cpukr.github.io/javaboard/admins.html#긴급-알림-켜기");
        assertThat(Files.readString(Path.of("manual/admins.md"))).contains("\n### 긴급 알림 켜기\n");

        var test = sendJson("POST", API + "/recipients/" + recipient.getId() + "/test", "emergency-super", PASSWORD, "");
        assertThat(test.statusCode()).as(test.body()).isEqualTo(200);
        assertThat(test.body()).contains("\"sent\":true");
        assertThat(MESSAGES).singleElement().asString()
                .startsWith("/bottest-only-token/sendMessage").contains("\"chat_id\":\"123456789\"", "시험 발송");
        assertThat(lastAudit(AuditAction.TELEGRAM_TEST.name()).get("detail").toString()).contains("sent=true");

        var updated = sendJson("PUT", API + "/recipients/" + recipient.getId(), "emergency-super", PASSWORD,
                "{\"name\":\"운영자\",\"chatId\":\"999\",\"kinds\":[\"" + JobFailureAlert.ID + "\"]}");
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        // One test every 5 seconds: at once it is refused; then the gap is moved back 5 seconds instead of waiting.
        var tooSoon = sendJson("POST", API + "/recipients/" + recipient.getId() + "/test", "emergency-super", PASSWORD, "");
        assertThat(tooSoon.statusCode()).isEqualTo(429);
        assertThat(tooSoon.body()).contains("시험 발송은 5초에 한 번 할 수 있습니다.");
        @SuppressWarnings("unchecked")
        var lastTest = (AtomicReference<Instant>) ReflectionTestUtils.getField(alertAdmin, "lastTest");
        lastTest.set(lastTest.get().minusSeconds(5));
        var failed = sendJson("POST", API + "/recipients/" + recipient.getId() + "/test", "emergency-super", PASSWORD, "");
        assertThat(failed.body()).contains("\"sent\":false", "chat not found");

        assertThat(sendJson("DELETE", API + "/recipients/" + recipient.getId(), "emergency-super", PASSWORD, "").statusCode())
                .isEqualTo(204);
        assertThat(recipients.count()).isZero();
    }

    @Test
    void otherAdministratorsCannotUseIt() throws Exception {
        var refused = sendJson("POST", API + "/recipients", "emergency-admin", PASSWORD,
                "{\"name\":\"운영자\",\"chatId\":\"123\",\"kinds\":[]}");
        assertThat(refused.statusCode()).isEqualTo(403);
    }

    @Test
    void aFailedJobIsSentOnceToTheRecipientsWhoChoseIt() {
        recipients.save(new TelegramRecipient("작업 담당", "111", List.of(JobFailureAlert.ID)));
        recipients.save(new TelegramRecipient("보안 담당", "222", List.of(RateLimitBurstAlert.ID)));

        adminAlerts.raise(AdminAlerts.JOB_FAILED, "Test.job", "예약 작업 실패: 시험 작업", "IllegalStateException at Test.job:1");
        adminAlerts.raise(AdminAlerts.JOB_FAILED, "Test.job", "예약 작업 실패: 시험 작업", "또 실패");
        adminAlerts.raise("TEST", "test:other", "다른 알림", null);

        assertThat(MESSAGES).singleElement().asString()
                .contains("\"chat_id\":\"111\"", "긴급 알림: 예약 작업 실패: 시험 작업", "Test.job:1");
        assertThat(sends.findAll()).singleElement().satisfies(send -> {
            assertThat(send.getKind()).isEqualTo(JobFailureAlert.ID);
            assertThat(send.getRecipients()).isEqualTo(1);
            assertThat(send.getFailures()).isZero();
        });
    }

    @Test
    void anAdministratorOverTheMemberInfoLimitIsASecurityAlert() {
        recipients.save(new TelegramRecipient("작업 담당", "111", List.of(JobFailureAlert.ID)));
        recipients.save(new TelegramRecipient("보안 담당", "222", List.of(SecurityAlert.ID)));
        adminAlerts.raise(PersonalViewPace.KIND, "hour:0", "회원 정보 조회 한도 넘음 (emergency-admin)", "정보 조회가 막혔습니다.");
        assertThat(MESSAGES).singleElement().asString().contains("\"chat_id\":\"222\"", "한도 넘음 (emergency-admin)");
    }

    /** The mail screen saves six settings at once: one alert, with what each was and is. */
    @Test
    void aSettingOnlySuperAdministratorsChangeIsToldWhicheverScreenSavesIt() throws Exception {
        recipients.save(new TelegramRecipient("작업 담당", "111", List.of(JobFailureAlert.ID)));
        recipients.save(new TelegramRecipient("보안 담당", "222", List.of(SecurityAlert.ID)));
        try {
            assertThat(mailServer("smtp.emergency.example", 465)).isEqualTo(204);
            assertThat(MESSAGES).singleElement().asString().contains("\"chat_id\":\"222\"",
                    "중요한 설정 바뀜 (emergency-super)", "메일(SMTP) 서버 주소 (mail.host): (빈 값) → smtp.emergency.example",
                    "(mail.port): 0 → 465").doesNotContain("mail.from");

            MESSAGES.clear();
            assertThat(mailServer("smtp.emergency.example", 465)).isEqualTo(204);
            assertThat(mailServer("not a host", 465)).isEqualTo(400);
            assertThat(MESSAGES).as("nothing changed").isEmpty();
        } finally {
            mailServer("", 0);
        }
        MESSAGES.clear();

        assertThat(setting("alert.sign_in_failures", "0")).isEqualTo(200);
        assertThat(setting("alert.sign_in_failures", "100")).isEqualTo(200);
        assertThat(MESSAGES).hasSize(2).first().asString().contains("(alert.sign_in_failures): 100 → 0");

        MESSAGES.clear();
        var footer = jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'footer.text'", String.class);
        assertThat(setting("footer.text", "긴급 알림 시험")).isEqualTo(200);
        assertThat(setting("footer.text", footer)).isEqualTo(200);
        assertThat(MESSAGES).as("open to other administrators").isEmpty();
    }

    /** Whoever takes the recipients off first is still told of, to those taken off. */
    @Test
    void takingARecipientOffIsToldToThatRecipient() throws Exception {
        var kept = recipients.save(new TelegramRecipient("보안 담당", "222", List.of(SecurityAlert.ID)));
        var path = API + "/recipients/" + kept.getId();

        assertThat(sendJson("PUT", path, "emergency-super", PASSWORD, """
                {"name":"보안 담당","chatId":"222","kinds":["SECURITY"]}""").statusCode()).isEqualTo(200);
        assertThat(MESSAGES).as("nothing changed").isEmpty();

        assertThat(sendJson("PUT", path, "emergency-super", PASSWORD, """
                {"name":"보안 담당","chatId":"555","kinds":[]}""").statusCode()).isEqualTo(200);
        assertThat(MESSAGES).singleElement().asString().contains("\"chat_id\":\"222\"",
                "받는 사람 고침: 보안 담당, 받는 텔레그램(chat id) 바뀜, 받을 알림: 없음").doesNotContain("555");

        var again = recipients.save(new TelegramRecipient("새 담당", "666", List.of(SecurityAlert.ID)));
        MESSAGES.clear();
        assertThat(sendJson("DELETE", API + "/recipients/" + again.getId(), "emergency-super", PASSWORD, "").statusCode())
                .isEqualTo(204);
        assertThat(MESSAGES).singleElement().asString().contains("\"chat_id\":\"666\"", "받는 사람 지움: 새 담당");
    }

    private int mailServer(String host, int port) throws Exception {
        return sendJson("PUT", "/api/admin/mail/server", "emergency-super", PASSWORD, """
                {"host":"%s","port":%d,"username":"","security":"","from":"","siteUrl":""}""".formatted(host, port)).statusCode();
    }

    private int setting(String key, String value) throws Exception {
        return sendJson("PUT", "/api/admin/settings", "emergency-super", PASSWORD, """
                {"settingKey":"%s","settingValue":"%s"}""".formatted(key, value)).statusCode();
    }

    @Test
    void anAlertNobodyConfirmedIsToldAgainWhenItComesBackOrGoesOnForAnotherDay() {
        recipients.save(new TelegramRecipient("작업 담당", "111", List.of(JobFailureAlert.ID)));
        raiseJob("다시 생긴 실패");
        raiseJob("바로 또");
        assertThat(MESSAGES).hasSize(1);

        // Quiet for two hours, then again.
        happened(Duration.ofHours(3), Duration.ofHours(2));
        raiseJob("조용하다 다시");
        raiseJob("바로 또");
        assertThat(MESSAGES).hasSize(2).last().asString().contains("조용하다 다시");

        // Going on without a pause: once a day.
        happened(Duration.ofHours(23), Duration.ofHours(1));
        raiseJob("하루가 안 됨");
        happened(Duration.ofHours(25), Duration.ofMinutes(90));
        raiseJob("하루 넘게 이어짐");
        raiseJob("바로 또");
        assertThat(MESSAGES).hasSize(3).last().asString().contains("하루 넘게 이어짐");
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
    void aServerErrorIsSentWithoutItsMessageOncePerTenMinutes() {
        recipients.save(new TelegramRecipient("개발 담당", "333", List.of(ServerErrorTelegramAlert.ID)));
        var error = new IllegalStateException("회원 someone@example.com 처리 실패");

        serverErrors.raise(error, 500, "GET", "/boards/emergency");
        serverErrors.raise(error, 500, "GET", "/boards/emergency");

        assertThat(MESSAGES).singleElement().asString()
                .contains("\"chat_id\":\"333\"", "긴급 알림: 서버 오류: IllegalStateException", "500 GET /boards/emergency")
                .doesNotContain("someone@example.com");
        assertThat(alertRows.findByConfirmedAtIsNullOrderByLastAtDesc()).anySatisfy(alert -> {
            assertThat(alert.getKind()).isEqualTo(ServerErrorAlerts.KIND);
            assertThat(alert.getOccurrences()).isEqualTo(1);
        });
    }

    @Test
    void operationWarningsAreSentWhenTheirAlertOpens() {
        recipients.save(new TelegramRecipient("운영 담당", "444", List.of(OperationsAlert.ID)));

        adminAlerts.raise(DiskSpaceCheck.KIND, "disk:/emergency-test", "디스크 공간 부족", "남은 공간 1GB");
        adminAlerts.raise(DiskSpaceCheck.KIND, "disk:/emergency-test", "디스크 공간 부족", "남은 공간 1GB");

        assertThat(MESSAGES).singleElement().asString().contains("\"chat_id\":\"444\"", "긴급 알림: 디스크 공간 부족");
    }

    @Test
    void aDatabaseInTroubleIsToldToTheRecipientsReadBefore() {
        recipients.save(new TelegramRecipient("운영 담당", "444", List.of(OperationsAlert.ID)));
        recipients.save(new TelegramRecipient("작업 담당", "111", List.of(JobFailureAlert.ID)));
        emergencyAlerts.remember();
        // As if the database were gone: what is there now is not read.
        recipients.deleteAll();

        events.publishEvent(new UrgentNotice("DB 응답 없음", "DB 서버를 확인하세요."));

        assertThat(MESSAGES).singleElement().asString()
                .contains("\"chat_id\":\"444\"", "긴급 알림: DB 응답 없음", "DB 서버를 확인하세요.");
        assertThat(sends.count()).isZero();
    }

    @Test
    void throttlingIsSentWhenARuleIsMetOncePerRepeatWindow() {
        recipients.save(new TelegramRecipient("보안 담당", "222", List.of(RateLimitBurstAlert.ID)));
        var now = Instant.now();
        for (int i = 0; i < 4; i++) {
            rateLimitLogs.save(new RateLimitLog(RateLimitArea.APP, "203.0.113." + i, null, Duration.ofMinutes(5), AgentKind.PROGRAM, "curl", null, null));
        }
        burst.check(now.plusSeconds(1));
        assertThat(MESSAGES).isEmpty();

        rateLimitLogs.save(new RateLimitLog(RateLimitArea.MCP, "203.0.113.9", null, Duration.ofMinutes(5), AgentKind.PROGRAM, "curl", null, null));
        burst.check(now.plusSeconds(2));
        burst.check(now.plusSeconds(2));
        assertThat(MESSAGES).singleElement().asString()
                .contains("\"chat_id\":\"222\"", "스로틀링 급증 (1분 안에 5회 이상)", "스로틀링 조건을 넘은 IP를 5번 막았습니다. 저절로 풀립니다.");
    }

    private String html(String path, String username) throws Exception {
        var response = send(request(path, username, PASSWORD).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }
}
