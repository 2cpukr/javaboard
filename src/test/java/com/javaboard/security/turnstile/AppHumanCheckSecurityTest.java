package com.javaboard.security.turnstile;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.support.FakeTurnstileServer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Signing up in the member app while the Turnstile check is on for sign-up ({@link AppHumanCheck}): refused without a
 * ticket, which only the check's page gives, to the one who passed it and for minutes. Usernames start with "ahc-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AppHumanCheckSecurityTest extends BoardWebTest {

    private static final String SECRET = "app-check-secret-key";
    private static final String SIGN_UP = "/api/v1/auth/register";
    private static final FakeTurnstileServer CLOUDFLARE = new FakeTurnstileServer(SECRET);
    private static final Pattern TICKET = Pattern.compile("data-human-ticket=\"([^\"]+)\"");

    @DynamicPropertySource
    static void verifyUrl(DynamicPropertyRegistry registry) {
        registry.add("javaboard.turnstile.verify-url", CLOUDFLARE::verifyUrl);
    }

    @AfterAll
    void stopCloudflare() {
        CLOUDFLARE.stop();
    }

    @BeforeEach
    void switchOn() {
        siteSettings().set(TurnstileSettings.SITE_KEY_KEY, "app-site-key");
        siteSettings().set(TurnstileSettings.SECRET_KEY_KEY, SECRET);
        siteSettings().set(TurnstileSettings.PLACES_KEY, "REGISTER");
        siteSettings().set(TurnstileSettings.ENABLED_KEY, "true");
    }

    @AfterEach
    void switchOff() {
        siteSettings().set(TurnstileSettings.ENABLED_KEY, "false");
    }

    private HttpResponse<String> signUp(String path, String username, String nickname, String ticket) throws Exception {
        var request = request(path).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"username":"%s","password":"%s","passwordConfirm":"%s","nickname":"%s","email":"%s@example.com",
                         "agreeTerms":true,"agreeCollection":true,"over14":true}"""
                        .formatted(username, PASSWORD, PASSWORD, nickname, username)));
        if (ticket != null) {
            request.header(AppHumanCheck.HEADER, ticket);
        }
        return send(request);
    }

    /** What the app's web view shows after Cloudflare's widget gave {@code token}. */
    private String checked(String token) throws Exception {
        return submitForm(browser(), AppHumanCheck.PAGE, AppHumanCheck.PAGE, Map.of("cf-turnstile-response", token)).body();
    }

    private static void assertAsked(HttpResponse<String> answer) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(403);
        assertThat((String) JsonPath.read(answer.body(), "$.code")).isEqualTo("HUMAN_CHECK_REQUIRED");
    }

    @Test
    void signingUpNeedsTheTicketOfThePageThatChecks() throws Exception {
        assertAsked(signUp(SIGN_UP, "ahc-one", "앱확인하나", null));
        assertAsked(signUp("/api/v1/auth/social/register", "ahc-one", "앱확인하나", null));

        var page = get(browser(), AppHumanCheck.PAGE);
        assertThat(page.body()).contains("class=\"cf-turnstile\"", "data-sitekey=\"app-site-key\"").doesNotContain(SECRET, "data-human-ticket");
        assertThat(page.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("https://challenges.cloudflare.com");
        assertThat(checked("wrong")).contains("challenge-failed").doesNotContain("data-human-ticket");
        assertThat(checked("down")).as("sign-up takes only a real pass").contains("challenge-unavailable").doesNotContain("data-human-ticket");

        var passed = TICKET.matcher(checked("good"));
        assertThat(passed.find()).isTrue();
        var done = signUp(SIGN_UP, "ahc-one", "앱확인하나", passed.group(1));
        assertThat(done.statusCode()).as(done.body()).isEqualTo(201);
    }

    @Test
    void aMadeUpOrRunOutTicketIsRefused() throws Exception {
        var passed = TICKET.matcher(checked("good"));
        assertThat(passed.find()).isTrue();
        var ticket = passed.group(1);
        var signature = ticket.substring(ticket.indexOf('.'));
        for (var bad : new String[] {"none", "1000" + signature, "9999999999" + signature, "9999999999.", ".", "x" + signature,
                ticket + "x", 1000 + "." + TurnstileSignature.of(SECRET, "app|1000|127.0.0.1"),
                "9999999999." + TurnstileSignature.of(SECRET, "app|9999999999|10.0.0.9")}) {
            assertAsked(signUp(SIGN_UP, "ahc-two", "앱확인둘", bad));
        }
    }

    @Test
    void signedInAppsAndSignInsAreNotAsked() throws Exception {
        members(Map.of("ahc-member", "앱확인회원"));
        var token = appToken("ahc-member", PASSWORD);
        assertThat(appCall("GET", "/api/v1/me", token, null).statusCode()).isEqualTo(200);
    }

    @Test
    void whileItIsOffNobodyIsAsked() throws Exception {
        switchOff();
        var done = signUp(SIGN_UP, "ahc-off", "앱확인꺼짐", null);
        assertThat(done.statusCode()).as(done.body()).isEqualTo(201);
        assertThat(get(browser(), AppHumanCheck.PAGE).body()).as("an app that asked just before").contains("data-human-ticket=\"none\"");
    }
}
