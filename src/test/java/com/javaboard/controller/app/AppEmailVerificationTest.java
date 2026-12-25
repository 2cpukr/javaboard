package com.javaboard.controller.app;

import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.support.AppSocialWebTest;
import com.javaboard.support.FakeSocialServer;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * With email verification on, the app is told with the member that the sign-up still waits for the mail (its 내 정보 and
 * comments say so), whichever way they signed up, until the mail's link is confirmed. Usernames and emails start with "appverify".
 */
@WithRecordedMail
class AppEmailVerificationTest extends AppSocialWebTest {

    @BeforeEach
    void switchOn() {
        siteSettings().set(EmailVerificationSettings.ENABLED_KEY, "true");
        RecordingMail.clear();
    }

    @AfterEach
    void switchOff() {
        siteSettings().set(EmailVerificationSettings.ENABLED_KEY, "false");
    }

    private static Map<String, Object> waitsFor(HttpResponse<String> signedUp) {
        assertThat(signedUp.statusCode()).as(signedUp.body()).isEqualTo(201);
        return JsonPath.read(signedUp.body(), "$.member.emailVerification");
    }

    private Map<String, Object> waitsFor(String token) throws Exception {
        return JsonPath.read(appCall("GET", "/api/v1/me", token, null).body(), "$.emailVerification");
    }

    private void confirmMailTo(String address) throws Exception {
        var path = RecordingMail.path(RecordingMail.to(address));
        assertThat(location(submitForm(browser(), "/login", EmailVerificationService.PATH,
                Map.of("token", path.substring(path.indexOf("token=") + "token=".length()))))).isEqualTo("/verify-email?done");
    }

    @Test
    void aSignUpWithAUsernameWaitsForItsMail() throws Exception {
        var signedUp = appSignUp("appverify-form", "Member!pass1", "앱인증회원", "appverify-form@example.com");
        assertThat(waitsFor(signedUp)).containsEntry("email", "appverify-form@example.com")
                .hasEntrySatisfying("cancelDate", day -> assertThat((String) day).matches("\\d{4}-\\d{2}-\\d{2}"));
        String token = JsonPath.read(signedUp.body(), "$.tokens.accessToken");
        assertThat(waitsFor(token)).containsEntry("email", "appverify-form@example.com");

        confirmMailTo("appverify-form@example.com");
        assertThat(waitsFor(token)).as("asked again when the member comes back to the app").isNull();
    }

    @Test
    void anSnsSignUpWaitsOnlyForAnEmailTheProviderDidNotCheck() throws Exception {
        var pkce = Pkce.create();
        var claimed = ticket("naver", new FakeSocialServer.User("appverify-n", "appverify.n@example.com", "앱인증네이버"), pkce);
        assertThat(waitsFor(signUp(claimed, pkce.verifier(), "앱인증네이버", "appverify.n@example.com")))
                .containsEntry("email", "appverify.n@example.com");
        assertThat(RecordingMail.to("appverify.n@example.com")).isNotNull();

        var checked = ticket("google", new FakeSocialServer.User("appverify-g", "appverify.g@example.com", "앱인증구글"), pkce);
        assertThat(waitsFor(signUp(checked, pkce.verifier(), "앱인증구글", "appverify.g@example.com"))).isNull();
    }
}
