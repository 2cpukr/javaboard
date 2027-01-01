package com.javaboard.controller.member;

import com.javaboard.domain.member.EmailVerification;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.ReauthRequired;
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
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Confirming who you are once more with a code mailed to the verified email (본인 재확인; the SNS way is in
 * {@code SocialLoginWebTest} and {@code AppSocialSignInTest}): only to a verified email, once a minute, a code works
 * once and only for its member, and with no way at all the page says to ask an administrator. It stands in front of a row
 * of 내 정보 only for an account without a password. Emails start with "rea".
 */
@WithRecordedMail
class ReauthTest extends SocialWebTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationRepository verifications;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping addresses;

    private static final Pattern CODE = Pattern.compile("확인 코드는 ([A-Z0-9]{8}) 입니다");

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

    /** The row of the email, which such an account opens after the confirmation only. */
    private static final String ROW = "/my/profile?edit=email";
    private static final Map<String, String> TARGET = Map.of("target", "email");

    private static Map<String, String> code(String typed) {
        return Map.of("target", "email", "code", typed);
    }

    @Test
    void aCodeMailedToTheVerifiedEmailConfirmsOnce() throws Exception {
        var browser = browser();
        long member = snsMember(browser, "rea-code", "rea.code@example.com");
        // 내 정보 itself is open; its rows lead to the confirmation, all but the ones that need none.
        siteSettings().set("policy.marketing.enabled", "true");
        try {
            assertThat(get(browser, "/my/profile").body())
                    .contains("<a id=\"row-email\" href=\"" + ROW + "\"", "<details id=\"row-consents\"")
                    .doesNotContain("<details id=\"row-email\"", "name=\"currentPassword\"", "value=\"rea.code@example.com\"");
        } finally {
            siteSettings().set("policy.marketing.enabled", "false");
        }
        // The nickname is changed without it.
        assertThat(get(browser, "/my/profile?edit=nickname").body())
                .containsPattern("<details [^>]*id=\"row-nickname\"[^>]*open").doesNotContain("id=\"reauth\"");
        assertThat(location(submitForm(browser, "/my/profile", "/my/nickname", Map.of("edit", "nickname", "nickname", "rea코드새닉"))))
                .isEqualTo("/my/profile?saved");
        assertThat(jdbcTemplate.queryForObject("SELECT nickname FROM user_profiles WHERE user_id = ?", String.class, member))
                .isEqualTo("rea코드새닉");
        assertThat(get(browser, ROW).body()).contains("id=\"reauth\"").doesNotContain("id=\"reauth-send-code\"");
        assertThat(location(submitForm(browser, ROW, "/my/reauth/email", TARGET)))
                .as("unverified email").isEqualTo(ROW + "&reauthError=noemail");
        assertThat(RecordingMail.SENT).isEmpty();

        verified(member);
        assertThat(get(browser, ROW).body()).contains("id=\"reauth-send-code\"", "id=\"reauth-naver\"");
        assertThat(location(submitForm(browser, ROW, "/my/reauth/email", TARGET))).isEqualTo(ROW + "&reauthCodeSent");
        assertThat(get(browser, ROW + "&reauthCodeSent").body()).contains("id=\"reauth-code-sent\"");
        var code = mailedCode();
        assertThat(RecordingMail.SENT.getFirst().getTo()).containsExactly("rea.code@example.com");
        assertThat(location(submitForm(browser, ROW, "/my/reauth/email", TARGET)))
                .as("once a minute").isEqualTo(ROW + "&reauthError=wait");

        // Someone else's code does nothing here.
        var other = browser();
        long otherMember = snsMember(other, "rea-other", "rea.other@example.com");
        verified(otherMember);
        RecordingMail.clear();
        submitForm(other, ROW, "/my/reauth/email", TARGET);
        var otherCode = mailedCode();
        for (var wrong : new String[]{otherCode, "WRONG234"}) {
            assertThat(location(submitForm(browser, ROW, "/my/reauth/email/confirm", code(wrong)))).isEqualTo(ROW + "&reauthError=code");
        }
        var change = Map.of("edit", "email", "email", "rea.code2@example.com");
        assertThat(location(submitForm(browser, ROW, "/my/email", change))).as("nothing is saved before the confirmation").isEqualTo(ROW);
        assertThat(get(browser, ROW).body()).contains("id=\"reauth-expired\"", "id=\"reauth-send-code\"");
        assertThat(emailOf(member)).isEqualTo("rea.code@example.com");

        // Typed in lower case with a dash, it still matches; then the new email is saved, and the code is spent.
        var typed = code.substring(0, 4).toLowerCase() + "-" + code.substring(4);
        assertThat(location(submitForm(browser, ROW, "/my/reauth/email/confirm", code(typed)))).isEqualTo(ROW);
        assertThat(get(browser, ROW).body()).containsPattern("<details [^>]*id=\"row-email\"[^>]*open")
                .contains("value=\"rea.code@example.com\"").doesNotContain("name=\"currentPassword\"");
        assertThat(location(submitForm(browser, ROW, "/my/email", change))).isEqualTo("/my/profile?saved");
        assertThat(emailOf(member)).isEqualTo("rea.code2@example.com");
        assertThat(location(submitForm(browser, ROW, "/my/reauth/email/confirm", code(code)))).as("used").isEqualTo(ROW + "&reauthError=code");
    }

    private String emailOf(long member) {
        return jdbcTemplate.queryForObject("SELECT email FROM user_profiles WHERE user_id = ?", String.class, member);
    }

    /**
     * 내 정보 is open to look at, so each change asks for itself ({@link ReauthRequired}). A new POST of the member's pages is
     * in neither list until someone decides which of the two it is.
     */
    @Test
    void everyChangeToTheAccountAsksWhoItIs() {
        var asks = new TreeSet<String>();
        var others = new TreeSet<String>();
        addresses.getHandlerMethods().forEach((address, handler) -> {
            if (address.getMethodsCondition().getMethods().contains(RequestMethod.POST)
                    && handler.getBeanType().getPackageName().equals(getClass().getPackageName())) {
                boolean asking = AnnotatedElementUtils.hasAnnotation(handler.getMethod(), ReauthRequired.class)
                        || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), ReauthRequired.class);
                address.getPatternValues().stream().filter(path -> path.startsWith("/my")).forEach((asking ? asks : others)::add);
            }
        });
        assertThat(asks).containsExactly("/my/email", "/my/password",
                "/my/social/{provider}/link", "/my/social/{provider}/unlink", "/my/username");
        assertThat(others).containsExactly(
                // Shows less of the member or ends a sign-in.
                "/my/ai", "/my/ai/apps/{id}/delete",
                // What others read of the member, easily put back (user decision 2026-12-26).
                "/my/bio",
                // Withdrawing an agreement is as easy as giving it.
                "/my/consents",
                // Mails the address the account already has.
                "/my/email-verification",
                // Puts right an address whose mail came back, only for who never verified one (MemberMailBounces).
                "/my/email-verification/address",
                "/my/icon", "/my/icon/delete",
                // What others read of the member too (user decision 2026-12-31).
                "/my/nickname",
                // How much of the site's AdSense the member sees.
                "/my/one-unit",
                // The confirmation itself.
                "/my/reauth/email", "/my/reauth/email/confirm", "/my/reauth/sns/{provider}",
                "/my/scraps/{id}/delete", "/my/sign-ins/end", "/my/sign-ins/end-others", "/my/signature",
                // Asks for the password itself, every time.
                "/my/withdraw");
    }

    /** An account with a password types it with the change; the code and the SNS sign-in are not offered to it. */
    @Test
    void anAccountWithAPasswordIsNotAskedForACode() throws Exception {
        members().member("rea-password", "Member!pass1", "rea비밀번호");
        var browser = browser();
        loginMember(browser, "rea-password", "Member!pass1");
        assertThat(get(browser, ROW).body()).contains("id=\"email-password\"").doesNotContain("id=\"reauth\"");
        assertThat(location(submitForm(browser, ROW, "/my/reauth/email", TARGET))).isEqualTo(ROW + "&reauthError=unavailable");
        assertThat(location(submitForm(browser, ROW, "/my/reauth/email/confirm", code("AAAA2222")))).isEqualTo(ROW + "&reauthError=unavailable");
        assertThat(RecordingMail.SENT).isEmpty();
    }

    @Test
    void withNoLinkedSnsAndNoVerifiedEmailTheMemberAsksAnAdministrator() throws Exception {
        var browser = browser();
        long member = snsMember(browser, "rea-none", "rea.none@example.com");
        jdbcTemplate.update("UPDATE site_settings SET setting_value = 'false' WHERE setting_key = 'social.naver.enabled'");
        try {
            var page = get(browser, ROW).body();
            assertThat(page).contains("id=\"reauth-none\"", "관리자에게 문의하세요").doesNotContain("id=\"reauth-naver\"");
        } finally {
            jdbcTemplate.update("UPDATE site_settings SET setting_value = 'true' WHERE setting_key = 'social.naver.enabled'");
        }
        assertThat(member).isPositive();
    }

    @Test
    void theAppGetsAOneTimeTicketForTheMailedCode() throws Exception {
        var registered = appSignUp("rea-app", "Member!pass1", "rea앱", "rea.app@example.com");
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
