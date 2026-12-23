package com.javaboard.controller.member;

import com.javaboard.domain.member.EmailVerification;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.reauth.ReauthService;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.SocialWebTest;
import com.javaboard.support.WithRecordedMail;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Confirming who you are once more with a code mailed to the verified email (본인 재확인; the SNS way is in
 * {@code SocialLoginWebTest} and {@code AppSocialSignInTest}): only to a verified email, once a minute, a code works
 * once and only for its member, and with no way at all the page says to ask an administrator. Emails start with "rea".
 */
@WithRecordedMail
class ReauthTest extends SocialWebTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationRepository verifications;


    private static final Pattern CODE = Pattern.compile("확인 코드: ([A-Z0-9]{8})");

    @BeforeEach
    void clearMail() {
        RecordingMail.clear();
    }

    /** Signs up through SNS (no password) in {@code browser}; returns the member's id. */
    private long snsMember(HttpClient browser, String id, String email) throws Exception {
        PROVIDERS.nextUser("naver", new FakeSocialServer.User(id, email, id + "닉"));
        assertThat(finishAtProvider(browser, "/oauth2/authorization/naver")).isEqualTo("/register/social");
        assertThat(location(submitForm(browser, "/register/social", "/register/social", socialSignUp(id + "닉", email))))
                .isEqualTo("/");
        return jdbcTemplate.queryForObject("SELECT user_id FROM user_profiles WHERE email = ?", Long.class, email);
    }

    private void verified(long userId) {
        jdbcTemplate.update("UPDATE user_profiles SET email_verified = TRUE WHERE user_id = ?", userId);
    }

    private static String mailedCode() {
        assertThat(RecordingMail.SENT).hasSize(1);
        var matcher = CODE.matcher(RecordingMail.SENT.getFirst().getText());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static Map<String, String> profile(String nickname, String email) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("nickname", nickname);
        fields.put("email", email);
        fields.put("newPassword", "");
        fields.put("newPasswordConfirm", "");
        return fields;
    }

    @Test
    void aCodeMailedToTheVerifiedEmailConfirmsOnce() throws Exception {
        var browser = browser();
        long member = snsMember(browser, "rea-code", "rea.code@example.com");
        assertThat(get(browser, "/my/profile/edit").body()).doesNotContain("id=\"reauth-send-code\"");
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/reauth/email", Map.of())))
                .as("unverified email").isEqualTo("/my/profile/edit?reauthError=noemail#reauth");
        assertThat(RecordingMail.SENT).isEmpty();

        verified(member);
        assertThat(get(browser, "/my/profile/edit").body()).contains("id=\"reauth-send-code\"", "id=\"reauth-naver\"");
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/reauth/email", Map.of())))
                .isEqualTo("/my/profile/edit?reauthCodeSent#reauth");
        var code = mailedCode();
        assertThat(RecordingMail.SENT.getFirst().getTo()).containsExactly("rea.code@example.com");
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/reauth/email", Map.of())))
                .as("once a minute").isEqualTo("/my/profile/edit?reauthError=wait#reauth");

        // Someone else's code does nothing here.
        var other = browser();
        long otherMember = snsMember(other, "rea-other", "rea.other@example.com");
        verified(otherMember);
        RecordingMail.clear();
        submitForm(other, "/my/profile/edit", "/my/reauth/email", Map.of());
        var otherCode = mailedCode();
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/reauth/email/confirm", Map.of("code", otherCode))))
                .isEqualTo("/my/profile/edit?reauthError=code#reauth");
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/reauth/email/confirm", Map.of("code", "WRONG234"))))
                .isEqualTo("/my/profile/edit?reauthError=code#reauth");
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/profile", profile("rea-code닉", "rea.code2@example.com"))))
                .as("nothing is saved before the confirmation").isEqualTo("/my/profile/edit?reauthExpired");

        // Typed in lower case with a dash, it still matches; then the new email is saved, and the code is spent.
        var typed = code.substring(0, 4).toLowerCase() + "-" + code.substring(4);
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/reauth/email/confirm", Map.of("code", typed))))
                .isEqualTo("/my/profile/edit");
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/profile", profile("rea-code닉", "rea.code2@example.com"))))
                .isEqualTo("/my/profile/edit?updated");
        assertThat(location(submitForm(browser, "/my/profile/edit", "/my/reauth/email/confirm", Map.of("code", code))))
                .as("used").isEqualTo("/my/profile/edit?reauthError=code#reauth");
    }

    @Test
    void withNoLinkedSnsAndNoVerifiedEmailTheMemberAsksAnAdministrator() throws Exception {
        var browser = browser();
        long member = snsMember(browser, "rea-none", "rea.none@example.com");
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = 'social.naver.enabled'");
        try {
            var page = get(browser, "/my/profile/edit").body();
            assertThat(page).contains("id=\"reauth-none\"", "관리자에게 문의하세요").doesNotContain("id=\"reauth-naver\"");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = 'social.naver.enabled'");
        }
        assertThat(member).isPositive();
    }

    @Test
    void theAppGetsAOneTimeTicketForTheMailedCode() throws Exception {
        var registered = appCall("POST", "/api/v1/auth/register", null, """
                {"username":"rea-app","password":"Member!pass1","passwordConfirm":"Member!pass1",
                 "nickname":"rea앱","email":"rea.app@example.com","agreeTerms":true,"agreeCollection":true,
                 "over14":true}""");
        assertThat(registered.statusCode()).as(registered.body()).isEqualTo(201);
        jdbcTemplate.update("UPDATE user_profiles SET email_verified = TRUE WHERE email = 'rea.app@example.com'");
        var token = appToken("rea-app", "Member!pass1");
        var options = appCall("GET", "/api/v1/me/reauth", token, null);
        assertThat((Boolean) JsonPath.read(options.body(), "$.required")).as("has a password").isFalse();
        assertThat((Boolean) JsonPath.read(options.body(), "$.email")).isTrue();

        assertThat(appCall("POST", "/api/v1/me/reauth/email", token, null).statusCode()).isEqualTo(202);
        assertThat(appCall("POST", "/api/v1/me/reauth/email", token, null).statusCode()).isEqualTo(429);
        var user = userRepository.findByUsername("rea-app").orElseThrow();
        for (int i = 1; i < MemberMailSettings.REAUTH_LIMIT.defaultValue(); i++) {
            verifications.save(new EmailVerification(user, "rea.app@example.com", "REAUTH", "rea-daily" + i, Instant.now()));
        }
        assertThat(appCall("POST", "/api/v1/me/reauth/email", token, null).body()).as("no more codes today")
                .contains(ReauthService.CODE_DAILY);
        var code = mailedCode();
        assertThat(appCall("POST", "/api/v1/me/reauth/email/confirm", token, "{\"code\":\"AAAA2222\"}").statusCode())
                .isEqualTo(400);
        var ticket = appCall("POST", "/api/v1/me/reauth/email/confirm", token, "{\"code\":\"" + code + "\"}");
        assertThat(ticket.statusCode()).as(ticket.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(ticket.body(), "$.reauthTicket")).isNotBlank();
    }
}
