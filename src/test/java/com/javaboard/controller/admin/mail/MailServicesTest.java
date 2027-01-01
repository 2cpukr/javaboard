package com.javaboard.controller.admin.mail;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.mail.MailRoutes;
import com.javaboard.service.mail.MailServer;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithMailServices;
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
 * Resend and Brevo on 메일 설정: one alone or one standing in for the other, when it fails and once its daily limit is
 * reached; the screen shows the chosen ones and whether the server has their keys, never a key. Username "msv-super".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithMailServices
class MailServicesTest extends BoardWebTest {

    private static final String RESEND = "smtp.resend.com";
    private static final String BREVO = "smtp-relay.brevo.com";
    private static final Map<String, String> DEFAULTS = Map.of(MailRoutes.FIRST_KEY, "smtp", MailRoutes.SECOND_KEY, MailRoutes.NONE,
            "mail.resend_daily", "100", "mail.brevo_daily", "300");

    @Autowired
    private MailAdminService admin;

    @Autowired
    private MailService mails;

    @BeforeAll
    void seed() {
        // What the mail screen saves here is put back after the class.
        siteSettings().keep(MailSettings.HOST_KEY, MailSettings.PORT_KEY, MailSettings.USERNAME_KEY, MailSettings.SECURITY_KEY,
                MailSettings.FROM_KEY, MailSettings.SITE_URL_KEY);
        DEFAULTS.keySet().forEach(key -> siteSettings().keep(key));
        members().admin("msv-super", PASSWORD, AdminRole.SUPER_ADMIN);
    }

    @BeforeEach
    void clean() {
        RecordingMail.clear();
        jdbcTemplate.update("DELETE FROM mail_service_usage");
        ReflectionTestUtils.setField(admin, "lastTest", new AtomicReference<>(Instant.EPOCH));
    }

    @AfterEach
    void back() {
        RecordingMail.clear();
        DEFAULTS.forEach(siteSettings()::set);
        jdbcTemplate.update("DELETE FROM outbox_jobs");
        jdbcTemplate.update("DELETE FROM admin_alerts WHERE kind IN ('MAIL_SERVICE_FAILED', 'SEND_DROPPED')");
    }

    private static String server(String first, String second, String limits) {
        return """
                {"first":"%s","second":"%s",%s"host":"localhost","from":"Javaboard <no-reply@example.test>","siteUrl":"https://board.example.test"}"""
                .formatted(first, second, limits);
    }

    private void choose(String first, String second, String limits) throws Exception {
        var saved = sendJson("PUT", "/api/admin/mail/server", "msv-super", PASSWORD, server(first, second, limits));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(204);
    }

    private List<String> hosts() {
        return RecordingMail.SERVERS.stream().map(MailServer::host).toList();
    }

    private Long sent(String service) {
        return jdbcTemplate.queryForObject("SELECT COALESCE(MAX(sent), 0) FROM mail_service_usage WHERE service = ?", Long.class, service);
    }

    @Test
    void oneServiceAloneSendsEverythingWithItsOwnAccount() throws Exception {
        choose("resend", "none", "");
        mails.send("msv@example.test", "제목", "본문");
        assertThat(RecordingMail.SERVERS).singleElement().satisfies(server -> {
            assertThat(server.host()).isEqualTo(RESEND);
            assertThat(server.port()).isEqualTo(587);
            assertThat(server.username()).isEqualTo("resend");
            assertThat(server.from()).contains("no-reply@example.test");
        });
        assertThat(sent("resend")).isEqualTo(1);
    }

    @Test
    void theOtherStandsInWhenOneFailsAndAdministratorsAreTold() throws Exception {
        choose("resend", "brevo", "");
        RecordingMail.FAILING.add(RESEND);
        mails.send("msv@example.test", "제목", "본문");
        assertThat(hosts()).containsExactly(BREVO);
        assertThat(sent("resend")).isZero();
        assertThat(sent("brevo")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT title FROM admin_alerts WHERE kind = 'MAIL_SERVICE_FAILED'", String.class))
                .isEqualTo("메일 서비스가 안 됨: Resend");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs", Integer.class)).isZero();

        RecordingMail.FAILING.add(BREVO);
        mails.send("msv-wait@example.test", "제목", "본문");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_jobs", Integer.class)).as("kept to try again").isEqualTo(1);
    }

    @Test
    void overTheDailyLimitTheOtherGoesFirstAndNothingIsHeldBack() throws Exception {
        choose("resend", "brevo", "\"resendDaily\":2,\"brevoDaily\":1,");
        for (int i = 0; i < 4; i++) {
            mails.send("msv@example.test", "제목", "본문");
        }
        assertThat(hosts()).as("both used up: as chosen").containsExactly(RESEND, RESEND, BREVO, RESEND);
        // The next day both start from nothing.
        jdbcTemplate.update("UPDATE mail_service_usage SET usage_date = DATEADD('DAY', -1, usage_date)");
        mails.send("msv@example.test", "제목", "본문");
        assertThat(hosts()).last().isEqualTo(RESEND);
        assertThat(sent("resend")).isEqualTo(1);
    }

    @Test
    void theTestMailGoesThroughThePickedOneAlone() throws Exception {
        choose("resend", "brevo", "");
        var test = "/api/admin/mail/test";
        assertThat(sendJson("POST", test, "msv-super", PASSWORD, "{\"to\":\"a@example.test\",\"service\":\"brevo\"}").statusCode()).isEqualTo(204);
        assertThat(hosts()).containsExactly(BREVO);
        ReflectionTestUtils.setField(admin, "lastTest", new AtomicReference<>(Instant.EPOCH));
        RecordingMail.FAILING.add(RESEND);
        assertThat(sendJson("POST", test, "msv-super", PASSWORD, "{\"to\":\"a@example.test\",\"service\":\"resend\"}").body()).contains("메일을 보내지 못했습니다");
        assertThat(hosts()).as("nobody stands in").containsExactly(BREVO);
        assertThat(sendJson("POST", test, "msv-super", PASSWORD, "{\"to\":\"a@example.test\",\"service\":\"smtp\"}").statusCode()).as("not chosen").isEqualTo(400);
    }

    @Test
    void theScreenShowsTheChosenServicesAndNeverAKey() throws Exception {
        choose("brevo", "none", "");
        var browser = browser();
        login(browser, "msv-super", PASSWORD);
        var page = page(browser, "/admin/mail");
        assertThat(page).contains("data-service=\"brevo\"", "data-copy=\"https://board.example.test/webhooks/mail/brevo\"", "name=\"brevoDaily\"")
                .doesNotContain("fake-", "name=\"service\"");
        assertThat(page.substring(page.indexOf("data-service=\"resend\""))).startsWith("data-service=\"resend\" hidden=\"hidden\"");

        assertThat(sendJson("PUT", "/api/admin/mail/server", "msv-super", PASSWORD, server("resend", "resend", "")).body())
                .contains(MailAdminService.SAME_TWICE);
        for (var bad : List.of(server("gmail", "none", ""), server("resend", "gmail", ""), server("resend", "none", "\"resendDaily\":-1,"))) {
            assertThat(sendJson("PUT", "/api/admin/mail/server", "msv-super", PASSWORD, bad).statusCode()).as(bad).isEqualTo(400);
        }
    }
}
