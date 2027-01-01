package com.javaboard.controller.admin.mail;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.mail.MailSecurity;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.outbox.OutboxQueue;
import com.javaboard.service.settings.GeneralSiteSettings;
import jakarta.mail.internet.InternetAddress;
import org.springframework.mail.SimpleMailMessage;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.member.verification.MailTemplates;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 메일 설정 (super administrators only): the SMTP server saved on the screen is used (the password stays in the
 * environment and is never shown), a test mail reports what the server answered, and the verification
 * template must keep its link. Usernames start with "mls-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class MailAdminTest extends BoardWebTest {

    private static final String SERVER = "/api/admin/mail/server";
    private static final String VERIFICATION = "/api/admin/mail/verification";
    private static final String TEST = "/api/admin/mail/test";
    private static final String TEMPLATES = "/api/admin/mail/templates/";

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private MailAdminService mailAdminService;

    @Autowired
    private MailService mailService;

    @Autowired
    private OutboxQueue outbox;

    @Autowired
    private MailTemplates mailTemplates;

    @BeforeAll
    void seed() {
        // These tests save on the mail screen; what it saves is put back after the class.
        siteSettings().keep(MailSettings.HOST_KEY, MailSettings.PORT_KEY, MailSettings.USERNAME_KEY, MailSettings.SECURITY_KEY,
                MailSettings.FROM_KEY, MailSettings.SITE_URL_KEY, EmailVerificationSettings.ENABLED_KEY,
                EmailVerificationSettings.HOURS_KEY, EmailVerificationSettings.SUBJECT_KEY, EmailVerificationSettings.BODY_KEY,
                MailTemplates.Kind.PASSWORD_RESET.subjectKey(), MailTemplates.Kind.PASSWORD_RESET.bodyKey());
        adminUserRepository.save(new AdminUser(userRepository.save(new User("mls-super", passwordEncoder.encode(PASSWORD))),
                AdminRole.SUPER_ADMIN));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(
                userRepository.save(new User("mls-admin", passwordEncoder.encode(PASSWORD))), AdminRole.ADMIN)));
    }

    @BeforeEach
    void clearMail() {
        RecordingMail.clear();
        ReflectionTestUtils.setField(mailAdminService, "lastTest", new AtomicReference<>(Instant.EPOCH));
    }

    @AfterEach
    void backToTheTestServer() {
        for (var key : List.of(MailSettings.HOST_KEY, MailSettings.USERNAME_KEY, MailSettings.SECURITY_KEY,
                MailSettings.FROM_KEY, MailSettings.SITE_URL_KEY)) {
            siteSettings().set(key, RecordingMail.TEST_SERVER.getOrDefault(key, ""));
        }
        siteSettings().set(MailSettings.PORT_KEY, 0);
        siteSettings().set(EmailVerificationSettings.ENABLED_KEY, false);
        siteSettings().set(EmailVerificationSettings.HOURS_KEY, 24);
    }

    private static String server(String host, int port, String security, String from, String siteUrl) {
        return "{\"host\":\"%s\",\"port\":%d,\"username\":\"sender\",\"security\":\"%s\",\"from\":\"%s\",\"siteUrl\":\"%s\"}"
                .formatted(host, port, security, from, siteUrl);
    }

    /** A server that refuses every mail, with the test site's sender and address. */
    private static String failingServer() {
        return server(RecordingMail.FAILING_HOST, 25, "NONE", "Javaboard <no-reply@example.test>", "https://board.example.test");
    }

    private static String verification(boolean enabled, String body) {
        return "{\"enabled\":%s,\"hours\":12,\"subject\":\"[{사이트이름}] 확인\",\"body\":\"%s\"}"
                .formatted(enabled, body);
    }

    private List<String> settingAudits() {
        return jdbcTemplate.queryForList("SELECT target_id FROM admin_audit_logs WHERE action = 'SITE_SETTING_UPDATE'",
                String.class);
    }

    @Test
    void onlySuperAdministratorsSeeTheScreenWithTheSavedServer() throws Exception {
        var admin = browser();
        login(admin, "mls-admin", PASSWORD);
        assertThat(get(admin, "/admin/mail").statusCode()).isEqualTo(403);
        assertThat(sendJson("POST", TEST, "mls-admin", PASSWORD, "{\"to\":\"a@example.test\"}").statusCode())
                .isEqualTo(403);

        var superAdmin = browser();
        login(superAdmin, "mls-super", PASSWORD);
        assertThat(get(superAdmin, "/admin/mail").body()).contains("id=\"server-form\"", "id=\"test-form\"",
                "id=\"verification-form\"", "value=\"localhost\"", "placeholder=\"smtp.example.com\"", "mail-ui/mail-", "href=\"/admin/mail\"")
                .doesNotContain("name=\"password\"");
    }

    @Test
    void theSavedServerIsUsedAndBadValuesAreRefused() throws Exception {
        var saved = sendJson("PUT", SERVER, "mls-super", PASSWORD,
                server("SMTP.Saved.Example.Test", 465, "ssl", "사이트 <saved@example.test>", "https://saved.example.test/"));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(204);
        assertThat(settingAudits()).contains(MailSettings.HOST_KEY, MailSettings.PORT_KEY, MailSettings.SITE_URL_KEY);

        assertThat(sendJson("POST", TEST, "mls-super", PASSWORD, "{\"to\":\"Admin@Example.test\"}").statusCode())
                .isEqualTo(204);
        assertThat(RecordingMail.SERVERS).singleElement().satisfies(server -> {
            assertThat(server.host()).isEqualTo("smtp.saved.example.test");
            assertThat(server.port()).isEqualTo(465);
            assertThat(server.security()).isEqualTo(MailSecurity.SSL);
            assertThat(server.username()).isEqualTo("sender");
        });
        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("Admin@Example.test");
            assertThat(mail.getFrom()).contains("saved@example.test");
        });
        assertThat(lastAudit("MAIL_TEST")).containsEntry("TARGET_ID", null);

        for (var bad : List.of(server("smtp example", 25, "", "", ""), server("", 70000, "", "", ""),
                server("", 0, "TLS1", "", ""), server("", 0, "", "not an address", ""),
                server("", 0, "", "", "https://saved.example.test/path"))) {
            assertThat(sendJson("PUT", SERVER, "mls-super", PASSWORD, bad).statusCode()).as(bad).isEqualTo(400);
        }
    }

    @Test
    void theSiteIsTheSenderWhenOnlyAnAddressWasSaved() throws Exception {
        siteSettings().set(GeneralSiteSettings.TITLE_KEY, "우리동네");
        try {
            sendJson("PUT", SERVER, "mls-super", PASSWORD, server("localhost", 0, "", "no-reply@example.test", "https://board.example.test"));
            assertThat(sendJson("POST", TEST, "mls-super", PASSWORD, "{\"to\":\"admin@example.test\"}").statusCode()).isEqualTo(204);
            var sender = new InternetAddress(RecordingMail.SENT.getLast().getFrom());
            assertThat(sender.getPersonal()).isEqualTo("우리동네");
            assertThat(sender.getAddress()).isEqualTo("no-reply@example.test");

            ReflectionTestUtils.setField(mailAdminService, "lastTest", new AtomicReference<>(Instant.EPOCH));
            sendJson("PUT", SERVER, "mls-super", PASSWORD, server("localhost", 0, "", "운영자 <no-reply@example.test>", "https://board.example.test"));
            assertThat(sendJson("POST", TEST, "mls-super", PASSWORD, "{\"to\":\"admin@example.test\"}").statusCode()).isEqualTo(204);
            assertThat(new InternetAddress(RecordingMail.SENT.getLast().getFrom()).getPersonal()).as("a name of its own stays").isEqualTo("운영자");
        } finally {
            siteSettings().set(GeneralSiteSettings.TITLE_KEY, "Javaboard");
        }
    }

    @Test
    void aTestMailReportsWhatWentWrongAndWaitsBetweenTries() throws Exception {
        sendJson("PUT", SERVER, "mls-super", PASSWORD, failingServer());
        var failed = sendJson("POST", TEST, "mls-super", PASSWORD, "{\"to\":\"admin@example.test\"}");
        assertProblem(failed, 400, TEST, "메일을 보내지 못했습니다.\n자세한 오류: Couldn't connect to host " + RecordingMail.FAILING_HOST);
        assertThat(sendJson("POST", TEST, "mls-super", PASSWORD, "{\"to\":\"admin@example.test\"}").statusCode())
                .isEqualTo(429);
        ReflectionTestUtils.setField(mailAdminService, "lastTest", new AtomicReference<>(Instant.EPOCH));
        assertThat(sendJson("POST", TEST, "mls-super", PASSWORD, "{\"to\":\"not an address\"}").statusCode())
                .isEqualTo(400);
    }

    @Test
    void aMailTheServerRefusedIsKeptAndSentLater() throws Exception {
        sendJson("PUT", SERVER, "mls-super", PASSWORD, failingServer());
        mailService.send("later@example.test", "다시 보낼 메일", "본문");
        assertThat(RecordingMail.SENT).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT attempts FROM outbox_jobs WHERE kind = 'MAIL'", Integer.class))
                .isEqualTo(1);
        // Not due yet: the next try waits a minute.
        outbox.work();
        assertThat(RecordingMail.SENT).isEmpty();

        // The mail server works again and the minute has passed.
        siteSettings().set(MailSettings.HOST_KEY, "localhost");
        jdbcTemplate.update("UPDATE outbox_jobs SET next_try_at = next_try_at - INTERVAL '2' MINUTE");
        outbox.work();
        assertThat(RecordingMail.SENT).extracting(SimpleMailMessage::getSubject).containsExactly("다시 보낼 메일");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs", Integer.class)).isZero();
    }

    @Test
    void aMailGivenUpAfterItsLastTryRaisesAnAdminAlert() throws Exception {
        sendJson("PUT", SERVER, "mls-super", PASSWORD, failingServer());
        mailService.send("given-up@example.test", "포기할 메일", "본문");
        jdbcTemplate.update("UPDATE outbox_jobs SET attempts = 4, next_try_at = next_try_at - INTERVAL '2' MINUTE");
        try {
            outbox.work();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs", Integer.class)).isZero();
            assertThat(jdbcTemplate.queryForList("SELECT title FROM admin_alerts WHERE kind = ?", String.class,
                    OutboxQueue.DROPPED_ALERT)).containsExactly("보내기 포기: MAIL");
        } finally {
            jdbcTemplate.update("DELETE FROM admin_alerts WHERE kind = ?", OutboxQueue.DROPPED_ALERT);
        }
    }

    @Test
    void aWaitingMailWhoseLinkExpiredIsDroppedInsteadOfSent() throws Exception {
        sendJson("PUT", SERVER, "mls-super", PASSWORD, failingServer());
        mailService.send("expired@example.test", "만료될 링크", "본문", Instant.now().plusSeconds(60));
        mailService.send("kept@example.test", "링크 없는 안내", "본문");
        assertThat(RecordingMail.SENT).isEmpty();

        // The server works again, but only after the link's time ran out.
        siteSettings().set(MailSettings.HOST_KEY, "localhost");
        jdbcTemplate.update("UPDATE outbox_jobs SET payload = REGEXP_REPLACE(payload, '\"expiresAt\":[0-9]+', '\"expiresAt\":1000') "
                + "WHERE payload LIKE '%만료될 링크%'");
        jdbcTemplate.update("UPDATE outbox_jobs SET next_try_at = next_try_at - INTERVAL '2' MINUTE");
        outbox.work();
        assertThat(RecordingMail.SENT).extracting(SimpleMailMessage::getSubject).containsExactly("링크 없는 안내");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs", Integer.class)).isZero();
    }

    @Test
    void verificationIsSavedWithATemplateThatKeepsTheLink() throws Exception {
        assertThat(sendJson("PUT", VERIFICATION, "mls-super", PASSWORD, verification(true, "{인증링크}"))
                .statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?",
                String.class, EmailVerificationSettings.HOURS_KEY)).isEqualTo("12");
        assertThat(settingAudits()).contains(EmailVerificationSettings.ENABLED_KEY, EmailVerificationSettings.HOURS_KEY);
        var noLink = sendJson("PUT", VERIFICATION, "mls-super", PASSWORD, verification(true, "링크 없는 본문"));
        assertThat(noLink.statusCode()).isEqualTo(400);
        assertThat(noLink.body()).contains(EmailVerificationSettings.INVALID_BODY);
    }

    @Test
    void theOtherMailsAreWrittenByAdministrators() throws Exception {
        var kind = MailTemplates.Kind.PASSWORD_RESET;
        var subject = mailTemplates.subject(kind);
        var body = mailTemplates.body(kind);
        try {
            var superAdmin = browser();
            login(superAdmin, "mls-super", PASSWORD);
            assertThat(page(superAdmin, "/admin/mail")).contains("본인 확인 코드 메일", "아이디 찾기 메일", "비밀번호 재설정 메일",
                    "value=\"[{사이트이름}] 본인 확인 코드 입니다\"", "value=\"[{사이트이름}] 아이디 안내 입니다\"", "value=\"[{사이트이름}] 비밀번호 재설정 입니다\"",
                    "확인 코드는 {확인코드} 입니다", "아이디는 {아이디} 입니다", "<code>{재설정링크}</code>는 꼭 넣어야 합니다");
            var saved = sendJson("PUT", TEMPLATES + "password-reset", "mls-super", PASSWORD, """
                    {"subject":" [{사이트이름}] 비밀번호 바꾸기 ","body":"{사이트이름}에서 보냅니다.\\r\\n{재설정링크} ({유효시간}시간)"}""");
            assertThat(saved.statusCode()).as(saved.body()).isEqualTo(204);
            var mail = mailTemplates.mail(kind, Map.of(MailTemplates.RESET_LINK, "https://example.com/r?t={유효시간}",
                    MailTemplates.HOURS, "1"));
            assertThat(mail.subject()).isEqualTo("[" + siteTitle() + "] 비밀번호 바꾸기");
            assertThat(mail.text()).as("values are never read as placeholders")
                    .isEqualTo(siteTitle() + "에서 보냅니다.\nhttps://example.com/r?t={유효시간} (1시간)");
            assertThat(settingAudits()).contains(kind.subjectKey(), kind.bodyKey());

            var noLink = sendJson("PUT", TEMPLATES + "password-reset", "mls-super", PASSWORD, """
                    {"subject":"제목","body":"링크 없는 본문"}""");
            assertThat(noLink.statusCode()).isEqualTo(400);
            assertThat(noLink.body()).contains(kind.invalidBody());
            var blank = sendJson("PUT", TEMPLATES + "password-reset", "mls-super", PASSWORD, """
                    {"subject":"","body":"{재설정링크}"}""");
            assertThat(blank.statusCode()).isEqualTo(400);
            assertThat(blank.body()).contains(EmailVerificationSettings.INVALID_SUBJECT);
            assertThat(mailTemplates.subject(kind)).as("nothing saved").isEqualTo("[{사이트이름}] 비밀번호 바꾸기");
            assertThat(sendJson("PUT", TEMPLATES + "nothing", "mls-super", PASSWORD, "{}").statusCode()).isEqualTo(404);
            assertThat(sendJson("PUT", TEMPLATES + "reauth", "mls-admin", PASSWORD, "{}").statusCode()).isEqualTo(403);
        } finally {
            siteSettings().set(kind.subjectKey(), subject);
            siteSettings().set(kind.bodyKey(), body);
        }
    }

    @Test
    void eachMailIsShownAndSentAsItStandsInItsBoxesWithoutSavingIt() throws Exception {
        var kind = MailTemplates.Kind.PASSWORD_RESET;
        var saved = mailTemplates.body(kind);
        var preview = sendJson("POST", TEMPLATES + "password-reset/preview", "mls-super", PASSWORD, """
                {"subject":"[{사이트이름}] 새 제목","body":"{재설정링크} ({유효시간}시간)"}""");
        assertThat(preview.statusCode()).as(preview.body()).isEqualTo(200);
        assertThat(preview.body()).contains("[" + siteTitle() + "] 새 제목",
                "https://example.com/reset-password?token=example (1시간)");
        assertThat(sendJson("POST", TEMPLATES + "reauth/preview", "mls-super", PASSWORD, """
                {"subject":"코드","body":"{확인코드} {유효분}분"}""").body()).contains("ABCD2345 10분");
        assertThat(sendJson("POST", TEMPLATES + "find-username/preview", "mls-super", PASSWORD, """
                {"subject":"아이디","body":"{아이디} {로그인링크}"}""").body()).contains("member1 https://example.com/login");
        assertThat(sendJson("POST", TEMPLATES + "verification/preview", "mls-super", PASSWORD, """
                {"subject":"인증","body":"{인증링크} {유효시간}시간","hours":7}""").body())
                .contains("https://example.com/verify-email?token=example 7시간");
        assertThat(RecordingMail.SENT).as("only shown").isEmpty();

        assertThat(sendJson("POST", TEMPLATES + "password-reset/preview", "mls-super", PASSWORD, """
                {"subject":"제목","body":"링크 없는 본문"}""").body()).contains(kind.invalidBody());
        assertThat(sendJson("POST", TEMPLATES + "nothing/preview", "mls-super", PASSWORD, "{}").statusCode()).isEqualTo(404);
        assertThat(sendJson("POST", TEMPLATES + "reauth/preview", "mls-admin", PASSWORD, "{}").statusCode()).isEqualTo(403);
        assertThat(sendJson("POST", TEMPLATES + "reauth/test", "mls-admin", PASSWORD, "{}").statusCode()).isEqualTo(403);

        assertThat(sendJson("POST", TEMPLATES + "password-reset/test", "mls-super", PASSWORD, """
                {"subject":"제목","body":"{재설정링크}","to":"not an address"}""").body()).contains(MailAdminService.INVALID_TO);
        var sent = sendJson("POST", TEMPLATES + "password-reset/test", "mls-super", PASSWORD, """
                {"subject":"[{사이트이름}] 새 제목","body":"{재설정링크}","to":"admin@example.test"}""");
        assertThat(sent.statusCode()).as(sent.body()).isEqualTo(204);
        assertThat(RecordingMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.getTo()).containsExactly("admin@example.test");
            assertThat(mail.getSubject()).isEqualTo("[" + siteTitle() + "] 새 제목");
            assertThat(mail.getText()).isEqualTo("https://example.com/reset-password?token=example");
        });
        assertThat(lastAudit("MAIL_TEST")).containsEntry("TARGET_ID", null);
        assertThat(sendJson("POST", TEMPLATES + "password-reset/test", "mls-super", PASSWORD, """
                {"subject":"제목","body":"{재설정링크}","to":"admin@example.test"}""").statusCode())
                .as("the test mail's wait").isEqualTo(429);
        assertThat(mailTemplates.body(kind)).as("nothing saved").isEqualTo(saved);
    }

    /** A word in braces the mail has no value for would reach the member as typed (사용자 요청 2027-01-01, "{링크}"). */
    @Test
    void aPlaceholderTheMailDoesNotHaveIsRefused() throws Exception {
        var saved = mailTemplates.body(MailTemplates.Kind.FIND_USERNAME);
        var link = "{\"subject\":\"아이디\",\"body\":\"{아이디} {링크} {링크} {인증링크}\"}";
        var told = "쓸 수 없는 말이 있습니다: {링크} {인증링크}. 넣을 수 있는 말: {사이트이름} {아이디} {로그인링크}";
        var refused = sendJson("PUT", TEMPLATES + "find-username", "mls-super", PASSWORD, link);
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains(told);
        assertThat(sendJson("POST", TEMPLATES + "find-username/preview", "mls-super", PASSWORD, link).body()).contains(told);
        assertThat(sendJson("PUT", TEMPLATES + "find-username", "mls-super", PASSWORD, """
                {"subject":"{이름} 아이디","body":"{아이디}"}""").body()).contains("쓸 수 없는 말이 있습니다: {이름}.");
        assertThat(mailTemplates.body(MailTemplates.Kind.FIND_USERNAME)).as("nothing saved").isEqualTo(saved);

        assertThat(sendJson("POST", TEMPLATES + "verification/preview", "mls-super", PASSWORD, """
                {"subject":"인증","body":"{인증링크} {아이디}","hours":7}""").body())
                .contains("쓸 수 없는 말이 있습니다: {아이디}. 넣을 수 있는 말: {사이트이름} {인증링크} {유효시간}");
    }

    private String siteTitle() {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'site.title'", String.class);
    }
}
