package com.javaboard.controller.app;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.member.AccountBoxRules;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The member's own account in the app: signing up with the web's rules plus the 14+ confirmation (signed in at once),
 * account recovery (off without mail) and withdrawal. Usernames start with "appacct-".
 */
class AppAccountTest extends WebIntegrationTest {

    @Autowired
    private SiteSettingRepository settings;

    @Autowired
    private AccountBoxRules boxRules;

    private static final String PASSWORD = "Member!pass1";

    private static String signUp(String username, String over14) {
        return """
                {"username":"%s","password":"%s","passwordConfirm":"%s","nickname":"%s닉","email":"%s@example.com",
                 "agreeTerms":true,"agreeCollection":true%s,"deviceName":"가입폰"}"""
                .formatted(username, PASSWORD, PASSWORD, username, username, over14 == null ? "" : ",\"over14\":" + over14);
    }

    @Test
    void theSignUpScreenReadsTheWebsAgreementsWithoutSigningIn() throws Exception {
        // The optional agreements are off unless this test switches one on (whatever ran before in this context).
        settings.findById("policy.marketing.enabled").ifPresent(settings::delete);
        settings.findById("policy.third_party.enabled").ifPresent(settings::delete);
        assertThat((List<String>) JsonPath.read(appCall("GET", "/api/v1/auth/register", null, null).body(),
                "$.consents[*].id")).as("optional agreements only when switched on").containsExactly("terms", "collection");
        var marketing = settings.save(new SiteSetting("policy.marketing.enabled", "true", "BOOLEAN", null));
        try {
            signUpScreenWithMarketing();
        } finally {
            settings.delete(marketing);
        }
    }

    private void signUpScreenWithMarketing() throws Exception {
        var form = appCall("GET", "/api/v1/auth/register", null, null);
        assertThat(form.statusCode()).as(form.body()).isEqualTo(200);
        assertThat((List<String>) JsonPath.read(form.body(), "$.consents[?(@.required == true)].id"))
                .containsExactly("terms", "collection");
        assertThat((List<String>) JsonPath.read(form.body(), "$.consents[?(@.id == 'marketing')].url"))
                .containsExactly("/legal/marketing");
        assertThat((List<String>) JsonPath.read(form.body(), "$.channels[*].id")).isNotEmpty();
        assertThat((String) JsonPath.read(form.body(), "$.privacyUrl")).isEqualTo("/legal/privacy");
    }

    @Test
    void theSignUpScreenTellsTheWebsRulesUnderItsBoxes() throws Exception {
        Map<String, String> hints = JsonPath.read(appCall("GET", "/api/v1/auth/register", null, null).body(), "$.hints");
        assertThat(hints).containsOnlyKeys("username", "password", "nickname");
        assertThat(get(browser(), "/register").body()).contains(hints.values());
    }

    /** The app checks its boxes with the web's own rules before sending, so a reason reads the same in both. */
    @Test
    void theSignUpScreenGetsTheRulesTheWebsBoxesCheck() throws Exception {
        Map<String, List<Map<String, String>>> rules = JsonPath.read(
                appCall("GET", "/api/v1/auth/register", null, null).body(), "$.rules");
        assertThat(rules).containsOnlyKeys("username", "password", "nickname", "email");
        rules.forEach((box, sent) -> assertThat(sent.stream()
                .map(rule -> new AccountBoxRules.BoxRule(rule.get("pattern"), rule.get("message"), rule.get("missing"))))
                .as(box).isEqualTo(boxRules.of(box)));
    }

    @Test
    void aMemberSignsUpInTheAppAndIsSignedInAtOnce() throws Exception {
        var response = appCall("POST", "/api/v1/auth/register", null, signUp("appacct-new", "true"));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(response.body(), "$.member.username")).isEqualTo("appacct-new");
        assertThat((Object) JsonPath.read(response.body(), "$.member.emailVerification")).as("no mail to wait for").isNull();
        String access = JsonPath.read(response.body(), "$.tokens.accessToken");
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_audit_logs a JOIN users u ON u.id = a.user_id "
                + "WHERE a.action = 'MEMBER_REGISTER' AND u.username = 'appacct-new'", Integer.class)).isEqualTo(1);
        assertThat(appSignIn("appacct-new", PASSWORD).statusCode()).isEqualTo(200);
    }

    @Test
    void signingUpNeedsTheAgeConfirmationAndTheWebsRules() throws Exception {
        for (var over14 : new String[] {null, "false"}) {
            var refused = appCall("POST", "/api/v1/auth/register", null, signUp("appacct-young", over14));
            assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
            assertThat((List<String>) JsonPath.read(refused.body(), "$.errors.over14")).as("at its own box")
                    .containsExactly("만 14세 이상만 가입할 수 있습니다.");
        }
        var noTerms = appCall("POST", "/api/v1/auth/register", null,
                signUp("appacct-noterms", "true").replace("\"agreeTerms\":true", "\"agreeTerms\":false"));
        assertThat(noTerms.statusCode()).isEqualTo(400);
        assertThat(noTerms.body()).contains("이용약관에 동의해 주세요.");
        var mismatch = appCall("POST", "/api/v1/auth/register", null,
                signUp("appacct-mismatch", "true").replace("\"passwordConfirm\":\"" + PASSWORD, "\"passwordConfirm\":\"Other!pass1"));
        assertThat(mismatch.statusCode()).isEqualTo(400);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE username LIKE 'appacct-%' AND username <> 'appacct-new' "
                + "AND username <> 'appacct-quit' AND username <> 'appacct-sns'", Integer.class)).isZero();
    }

    @Test
    void accountRecoveryIsOffWithoutMail() throws Exception {
        var info = appCall("GET", "/api/v1/app", null, null);
        assertThat((Boolean) JsonPath.read(info.body(), "$.accountRecovery")).isFalse();
        assertThat(appCall("POST", "/api/v1/auth/find-username", null, "{\"email\":\"x@example.com\"}").statusCode())
                .isEqualTo(404);
        assertThat(appCall("POST", "/api/v1/auth/find-password", null,
                "{\"username\":\"appacct-x\",\"email\":\"x@example.com\"}").statusCode()).isEqualTo(404);
    }

    @Test
    void aMemberWithdrawsWithTheirPasswordAndEverySignInEnds() throws Exception {
        var registered = appCall("POST", "/api/v1/auth/register", null, signUp("appacct-quit", "true"));
        String first = JsonPath.read(registered.body(), "$.tokens.accessToken");
        String second = JsonPath.read(appSignIn("appacct-quit", PASSWORD).body(), "$.tokens.accessToken");

        var wrong = appCall("DELETE", "/api/v1/me", first, "{\"password\":\"wrong-password\"}");
        assertThat(wrong.statusCode()).as(wrong.body()).isEqualTo(400);
        assertThat(appCall("DELETE", "/api/v1/me", null, "{\"password\":\"" + PASSWORD + "\"}").statusCode()).isEqualTo(401);

        assertThat(appCall("DELETE", "/api/v1/me", first, "{\"password\":\"" + PASSWORD + "\"}").statusCode()).isEqualTo(204);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM users WHERE username = 'appacct-quit'", String.class))
                .isEqualTo("WITHDRAWN");
        assertThat(appCall("GET", "/api/v1/me", first, null).statusCode()).isEqualTo(401);
        assertThat(appCall("GET", "/api/v1/me", second, null).statusCode()).as("the other device too").isEqualTo(401);
        assertThat(appSignIn("appacct-quit", PASSWORD).statusCode()).isEqualTo(401);
    }
}
