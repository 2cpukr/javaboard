package com.javaboard.controller.mail;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.support.MailReports;
import com.javaboard.support.WithMailServices;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.http.HttpRequest.BodyPublishers;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Anyone can reach the addresses Resend and Brevo report to, so only what proves itself is believed: a signature over
 * this very body a few minutes old at most, or the token. Username "mws-member".
 */
@WithMailServices
class MailWebhookSecurityTest extends BoardWebTest {

    private static final String EMAIL = "mws-member@example.test";

    @BeforeEach
    void member() {
        if (userRepository.findByUsername("mws-member").isEmpty()) {
            members().member("mws-member", PASSWORD, "mws닉");
        }
        jdbcTemplate.update("UPDATE user_profiles SET email = ?, email_bounce = NULL, email_bounced_at = NULL WHERE user_id = ?", EMAIL,
                members().id("mws-member"));
    }

    private int report(String path, String body, Map<String, String> headers) throws Exception {
        var request = request(path).header("Content-Type", "application/json").POST(BodyPublishers.ofString(body));
        headers.forEach(request::header);
        var answer = send(request);
        assertThat(answer.headers().allValues("set-cookie")).as("no session").isEmpty();
        return answer.statusCode();
    }

    private String bounce() {
        return jdbcTemplate.queryForObject("SELECT email_bounce FROM user_profiles WHERE email = ?", String.class, EMAIL);
    }

    @Test
    void resendsReportCountsOnlyWithItsOwnFreshSignature() throws Exception {
        var body = MailReports.resend(EMAIL, "Permanent", "General", "550 5.1.1 user unknown");
        var signed = MailReports.signed(body, Instant.now());
        assertThat(report(MailReports.RESEND, body, Map.of())).isEqualTo(401);
        assertThat(report(MailReports.RESEND, body.replace("5.1.1", "5.1.2"), signed)).as("another body").isEqualTo(401);
        assertThat(report(MailReports.RESEND, body, MailReports.signed(body, Instant.now().minusSeconds(3600)))).as("sent again later").isEqualTo(401);
        assertThat(report(MailReports.RESEND, body, Map.of("svix-id", "msg_1", "svix-timestamp", "soon",
                "svix-signature", signed.get("svix-signature")))).isEqualTo(401);
        assertThat(bounce()).isNull();
        assertThat(report(MailReports.RESEND, body, signed)).isEqualTo(200);
        assertThat(bounce()).isEqualTo("NO_ADDRESS");
    }

    @Test
    void brevosReportCountsOnlyWithItsToken() throws Exception {
        var body = MailReports.brevo("hard_bounce", EMAIL.toUpperCase(), "552 mailbox full");
        assertThat(report(MailReports.BREVO, body, Map.of())).isEqualTo(401);
        assertThat(report(MailReports.BREVO, body, MailReports.token("guess"))).isEqualTo(401);
        assertThat(bounce()).isNull();
        assertThat(report(MailReports.BREVO, body, MailReports.token(WithMailServices.BREVO_TOKEN))).isEqualTo(200);
        assertThat(bounce()).isEqualTo("MAILBOX_FULL");
    }

    @Test
    void whatIsNoBounceOrNobodysChangesNothing() throws Exception {
        var token = MailReports.token(WithMailServices.BREVO_TOKEN);
        for (var event : new String[]{"delivered", "deferred", "opened", "something_new"}) {
            assertThat(report(MailReports.BREVO, MailReports.brevo(event, EMAIL, "4.2.2"), token)).as(event).isEqualTo(200);
        }
        assertThat(report(MailReports.BREVO, MailReports.brevo("hard_bounce", "nobody-mws@example.test", ""), token))
                .as("does not tell who is a member").isEqualTo(200);
        var later = MailReports.resend(EMAIL, "Transient", "General", "451 try again later");
        assertThat(report(MailReports.RESEND, later, MailReports.signed(later, Instant.now()))).isEqualTo(200);
        assertThat(bounce()).isNull();
        assertThat(report(MailReports.BREVO, "not json", token)).isEqualTo(400);
        assertThat(report("/webhooks/mail/smtp", "{}", token)).isEqualTo(404);
        assertThat(report("/webhooks/mail/other", "{}", token)).isEqualTo(404);
    }
}
