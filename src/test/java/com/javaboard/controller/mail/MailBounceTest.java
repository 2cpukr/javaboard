package com.javaboard.controller.mail;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.support.MailReports;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithMailServices;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpRequest.BodyPublishers;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A verification mail that came back: the member reads why and puts the address right where it says so, the
 * administrator sees the reason in the member list and the mail request record. Usernames start with "mbc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithMailServices
class MailBounceTest extends BoardWebTest {

    private static final String FIX = "/my/email-verification/address";

    @BeforeAll
    void seed() {
        siteSettings().set(EmailVerificationSettings.ENABLED_KEY, "true");
        members().admin("mbc-super", PASSWORD, AdminRole.SUPER_ADMIN);
    }

    @AfterAll
    void switchOff() {
        siteSettings().set(EmailVerificationSettings.ENABLED_KEY, "false");
    }

    @BeforeEach
    void clearMail() {
        RecordingMail.clear();
    }

    private HttpClient signedUp(String username) throws Exception {
        submitForm(browser(), "/register", "/register", signUpFields(username, PASSWORD, username + "-닉", username + "@example.test"));
        return member(username);
    }

    private void comesBack(String email, String event, String reason) throws Exception {
        var request = request(MailReports.BREVO).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(MailReports.brevo(event, email, reason)));
        MailReports.token(WithMailServices.BREVO_TOKEN).forEach(request::header);
        assertThat(send(request).statusCode()).isEqualTo(200);
    }

    private Map<String, Object> profile(String username) {
        return jdbcTemplate.queryForMap("SELECT p.email, p.email_bounce FROM user_profiles p JOIN users u ON u.id = p.user_id WHERE u.username = ?", username);
    }

    private int told(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications n JOIN users u ON u.id = n.user_id "
                + "WHERE u.username = ? AND n.notification_type = 'MAIL_BOUNCED'", Integer.class, username);
    }

    @Test
    void anAddressThatDoesNotExistIsPutRightWhereTheMemberReadsSo() throws Exception {
        var member = signedUp("mbc-typo");
        assertThat(page(member, "/my")).contains("이메일 인증 전입니다.").doesNotContain("id=\"email-bounce\"");
        comesBack("mbc-typo@example.test", "hard_bounce", "550 5.1.1 no such user");
        comesBack("mbc-typo@example.test", "hard_bounce", "550 5.1.1 no such user");

        assertThat(page(member, "/my")).contains("없는 메일 주소입니다. 주소를 확인해 주세요.", "id=\"email-fix\"", "value=\"mbc-typo@example.test\"",
                "가입이 취소됩니다.").doesNotContain("이메일 인증 전입니다.");
        assertThat(told("mbc-typo")).as("told once").isEqualTo(1);
        assertThat(page(member, "/notifications")).contains("로 보낸 메일이 되돌아왔습니다(없는 주소).");

        RecordingMail.clear();
        assertThat(location(submitForm(member, "/my", FIX, Map.of("email", "not an address", "home", "true")))).isEqualTo("/my");
        assertThat(page(member, "/my")).contains("id=\"email-fix-error\"", "value=\"not an address\"");
        assertThat(RecordingMail.SENT).isEmpty();
        assertThat(location(submitForm(member, "/my", FIX, Map.of("email", "MBC-Right@example.test", "home", "true")))).isEqualTo("/my?verificationSent");
        assertThat(RecordingMail.to("mbc-right@example.test").getText()).contains("/verify-email?token=");
        assertThat(profile("mbc-typo")).containsEntry("EMAIL", "mbc-right@example.test").containsEntry("EMAIL_BOUNCE", null);
        assertThat(page(member, "/my")).contains("이메일 인증 전입니다.").doesNotContain("id=\"email-bounce\"");
    }

    @Test
    void onlyASignUpNeverFinishedIsPutRightWithoutThePassword() throws Exception {
        var member = signedUp("mbc-old");
        jdbcTemplate.update("UPDATE user_profiles SET email_verified_at = CURRENT_TIMESTAMP WHERE email = 'mbc-old@example.test'");
        var refusing = submitForm(member, "/my", FIX, Map.of("email", "mbc-other@example.test"));
        assertThat(location(refusing)).isEqualTo("/my/profile");
        comesBack("mbc-old@example.test", "hard_bounce", "550 5.1.1 no such user");
        assertThat(page(member, "/my")).contains("없는 메일 주소입니다.", "href=\"/my/profile?edit=email\"").doesNotContain("id=\"email-fix\"");
        submitForm(member, "/my", FIX, Map.of("email", "mbc-other@example.test"));
        assertThat(profile("mbc-old")).containsEntry("EMAIL", "mbc-old@example.test");
    }

    @Test
    void aFullMailboxIsSentToAgainAndTheDailyLimitStays() throws Exception {
        var member = signedUp("mbc-full");
        comesBack("mbc-full@example.test", "soft_bounce", "452 4.2.2 over quota");
        assertThat(page(member, "/my")).contains("메일함이 가득 차 인증 메일을 받지 못했습니다.", "인증 메일 다시 보내기", "주소 바꾸기");
        jdbcTemplate.update("UPDATE email_verifications SET created_at = DATEADD('SECOND', -61, created_at) "
                + "WHERE user_id = (SELECT id FROM users WHERE username = 'mbc-full')");
        RecordingMail.clear();
        submitForm(member, "/my", "/my/email-verification", Map.of("home", "true"));
        assertThat(RecordingMail.SENT).hasSize(1);
        assertThat(profile("mbc-full")).containsEntry("EMAIL_BOUNCE", null);

        comesBack("mbc-full@example.test", "blocked", "");
        assertThat(page(member, "/my")).contains("메일을 받지 못하는 주소입니다. 다른 주소를 써 주세요.", "id=\"email-fix\"");
        siteSettings().set(MemberMailSettings.VERIFICATION_LIMIT.key(), "1");
        try {
            submitForm(member, "/my", FIX, Map.of("email", "mbc-more@example.test"));
            assertThat(page(member, "/my/profile")).contains("오늘은 인증 메일을 더 보낼 수 없습니다.");
            assertThat(profile("mbc-full")).containsEntry("EMAIL", "mbc-full@example.test");
        } finally {
            siteSettings().set(MemberMailSettings.VERIFICATION_LIMIT.key(), "5");
        }
    }

    @Test
    void administratorsSeeWhyInTheMemberListAndTheRequestRecord() throws Exception {
        signedUp("mbc-seen");
        comesBack("mbc-seen@example.test", "hard_bounce", "550 5.1.1 no such user");
        var admin = browser();
        login(admin, "mbc-super", PASSWORD);
        assertThat(page(admin, "/admin/members")).contains("메일 되돌아옴: 없는 주소");
        assertThat(page(admin, "/admin/mail-requests")).contains("되돌아옴", "없는 주소", "example.test", "도메인 차단");
        assertThat(jdbcTemplate.queryForMap("SELECT r.result, r.failure FROM mail_request_logs r JOIN users u ON u.id = r.user_id "
                + "WHERE u.username = 'mbc-seen'")).containsEntry("RESULT", "BOUNCED").containsEntry("FAILURE", "NO_ADDRESS");
    }
}
