package com.javaboard.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HTTP tests of an SNS sign-in the member app starts in its browser ({@code /app/social/<provider>}): the browser's part
 * up to the app's address, and the requests the app makes with what it got there.
 */
public abstract class AppSocialWebTest extends SocialWebTest {

    protected static final String CALLBACK = "javaboard://auth";
    protected static final String WAITING = "/api/v1/auth/social/signup";
    protected static final String REGISTER = "/api/v1/auth/social/register";
    protected static final String LINK = "/api/v1/auth/social/link";

    /** A PKCE pair: the verifier the app keeps and its S256 challenge. */
    protected record Pkce(String verifier, String challenge) {
        public static Pkce create() throws Exception {
            var verifier = (UUID.randomUUID() + "-" + UUID.randomUUID()).replace("-", "");
            var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return new Pkce(verifier, Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
        }
    }

    /** Starts the app's SNS sign-in in a browser and returns where the provider's answer sends it (whole address). */
    protected String startInApp(HttpClient browser, String provider, FakeSocialServer.User user, Pkce pkce) throws Exception {
        PROVIDERS.nextUser(provider, user);
        return startInApp(browser, provider, pkce);
    }

    protected String startInApp(HttpClient browser, String provider, Pkce pkce) throws Exception {
        var start = browser.send(htmlRequest("/app/social/" + provider + "?challenge=" + pkce.challenge()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(start.statusCode()).as(start.body()).isEqualTo(302);
        assertThat(location(start)).isEqualTo("/oauth2/authorization/" + provider);
        return appAddress(providerAnswer(browser, "/oauth2/authorization/" + provider));
    }

    /** The app address a page sent the browser to (the whole Location, scheme included). */
    protected static String appAddress(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(302);
        return response.headers().firstValue(HttpHeaders.LOCATION).orElseThrow();
    }

    /** The one parameter the app's address came with. */
    protected static Map<String, String> query(String appAddress) {
        assertThat(appAddress).startsWith(CALLBACK + "?").doesNotContain("&");
        var query = URI.create(appAddress).getRawQuery();
        var name = query.substring(0, query.indexOf('='));
        return Map.of(name, URLDecoder.decode(query.substring(query.indexOf('=') + 1), StandardCharsets.UTF_8));
    }

    /** The ticket of an SNS account nobody has here yet, or whose email an account already has. */
    protected String ticket(String provider, FakeSocialServer.User user, Pkce pkce) throws Exception {
        var back = query(startInApp(browser(), provider, user, pkce));
        assertThat(back).containsOnlyKeys("signup");
        return back.get("signup");
    }

    protected HttpResponse<String> exchange(String code, String verifier) throws Exception {
        return appCall("POST", "/api/v1/auth/social/exchange", null,
                "{\"code\":\"" + code + "\",\"verifier\":\"" + verifier + "\",\"deviceName\":\"SNS폰\"}");
    }

    /** What the app's sign-up screen asks first. */
    protected HttpResponse<String> waiting(String ticket, String verifier) throws Exception {
        return appCall("POST", WAITING, null, "{\"ticket\":\"" + ticket + "\",\"verifier\":\"" + verifier + "\"}");
    }

    /** Sends the app's SNS sign-up screen with every agreement. */
    protected HttpResponse<String> signUp(String ticket, String verifier, String nickname, String email) throws Exception {
        return appCall("POST", REGISTER, null, signUpBody(ticket, verifier, nickname, email));
    }

    protected static String signUpBody(String ticket, String verifier, String nickname, String email) {
        return """
                {"ticket":"%s","verifier":"%s","nickname":"%s","email":"%s","agreeTerms":true,"agreeCollection":true,
                 "over14":true,"deviceName":"SNS폰"}""".formatted(ticket, verifier, nickname, email);
    }

    protected HttpResponse<String> link(String ticket, String verifier, String password) throws Exception {
        return appCall("POST", LINK, null, """
                {"ticket":"%s","verifier":"%s","password":"%s","deviceName":"SNS폰"}""".formatted(ticket, verifier, password));
    }

    /** A new member through the provider, signed up in the app with what it shared; the access token. */
    protected String signedUp(String provider, FakeSocialServer.User user) throws Exception {
        var pkce = Pkce.create();
        var done = signUp(ticket(provider, user, pkce), pkce.verifier(), user.nickname(), user.email());
        assertThat(done.statusCode()).as(done.body()).isEqualTo(201);
        return JsonPath.read(done.body(), "$.tokens.accessToken");
    }

    /** A member with a password ({@code Member!pass1}), signed up in the app. */
    protected void member(String username, String nickname) throws Exception {
        var registered = appSignUp(username, "Member!pass1", nickname, username + "@example.com");
        assertThat(registered.statusCode()).as(registered.body()).isEqualTo(201);
    }

    protected int links(String providerUserId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_oauth_accounts WHERE provider_user_id = ?",
                Integer.class, providerUserId);
    }
}
