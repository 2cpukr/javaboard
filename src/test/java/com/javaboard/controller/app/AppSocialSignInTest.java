package com.javaboard.controller.app;

import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.app.AppReauthTickets;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.support.FakeSocialServer;
import org.springframework.beans.factory.annotation.Autowired;
import com.javaboard.support.SocialWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SNS sign-in and sign-up started by the member app in its browser ({@code /app/social/<provider>}): the web steps
 * (provider, sign-up page, link page) end at the app's address with a one-time code instead of a web sign-in, and the
 * app trades the code and its PKCE verifier for tokens. Provider ids and emails start with "appsns".
 */
class AppSocialSignInTest extends SocialWebTest {

    private static final String CALLBACK = "javaboard://auth";
    private static final String OWNER = "{\"password\":\"Member!pass1\"}";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AppSignInCodeService signInCodes;

    @Autowired
    private AppReauthTickets tickets;

    /** A PKCE pair: the verifier the app keeps and its S256 challenge. */
    private record Pkce(String verifier, String challenge) {
        static Pkce create() throws Exception {
            var verifier = (UUID.randomUUID() + "-" + UUID.randomUUID()).replace("-", "");
            var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return new Pkce(verifier, Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
        }
    }

    /** Starts the app's SNS sign-in in a browser and returns where the provider's answer sends it (whole address). */
    private String startInApp(HttpClient browser, String provider, FakeSocialServer.User user, Pkce pkce) throws Exception {
        var start = browser.send(htmlRequest("/app/social/" + provider + "?challenge=" + pkce.challenge()).GET().build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        assertThat(start.statusCode()).as(start.body()).isEqualTo(302);
        assertThat(location(start)).isEqualTo("/oauth2/authorization/" + provider);
        PROVIDERS.nextUser(provider, user);
        return appAddress(providerAnswer(browser, "/oauth2/authorization/" + provider));
    }

    /** Presses the button of the page that asks before linking. */
    private java.net.http.HttpResponse<String> confirmLink(HttpClient browser, String path) throws Exception {
        return submitForm(browser, path, path.substring(0, path.indexOf('?')),
                Map.of("ticket", URLDecoder.decode(path.substring(path.indexOf('=') + 1), StandardCharsets.UTF_8)));
    }

    /** The app address a page sent the browser to (the whole Location, scheme included). */
    private static String appAddress(java.net.http.HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(302);
        return response.headers().firstValue(HttpHeaders.LOCATION).orElseThrow();
    }

    private static Map<String, String> query(String appAddress) {
        assertThat(appAddress).startsWith(CALLBACK + "?");
        var query = URI.create(appAddress).getRawQuery();
        var name = query.substring(0, query.indexOf('='));
        return Map.of(name, URLDecoder.decode(query.substring(query.indexOf('=') + 1), StandardCharsets.UTF_8));
    }

    private java.net.http.HttpResponse<String> exchange(String code, String verifier) throws Exception {
        return appCall("POST", "/api/v1/auth/social/exchange", null,
                "{\"code\":\"" + code + "\",\"verifier\":\"" + verifier + "\",\"deviceName\":\"SNS폰\"}");
    }

    @Test
    void theAppInformationListsTheEnabledProvidersAndWhereToStart() throws Exception {
        var info = appCall("GET", "/api/v1/app", null, null);
        assertThat(info.statusCode()).isEqualTo(200);
        List<String> ids = JsonPath.read(info.body(), "$.socialProviders[*].id");
        assertThat(ids).containsExactly("naver", "kakao", "google", "apple");
        assertThat((String) JsonPath.read(info.body(), "$.socialProviders[1].startPath")).isEqualTo("/app/social/kakao");
        assertThat((String) JsonPath.read(info.body(), "$.socialProviders[1].label")).isEqualTo("카카오");
        assertThat((String) JsonPath.read(info.body(), "$.signInCallback")).isEqualTo(CALLBACK);
    }

    @Test
    void aNewUserSignsUpInTheAppsBrowserAndTheAppTradesTheCodeOnce() throws Exception {
        var browser = browser();
        var pkce = Pkce.create();
        var user = new FakeSocialServer.User("880001", "appsns.new@example.com", "앱SNS새회원");
        assertThat(startInApp(browser, "kakao", user, pkce)).endsWith("/register/social");
        var done = appAddress(submitForm(browser, "/register/social", "/register/social",
                socialSignUp(user.nickname(), user.email())));
        var code = query(done).get("code");
        assertThat(code).isNotBlank();
        // The browser itself is not signed in.
        assertThat(location(get(browser, "/my/profile"))).contains("/login");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_sign_in_codes WHERE code_hash = ?",
                Integer.class, code)).as("only the hash is kept").isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs WHERE action = 'SOCIAL_LOGIN_SUCCESS' "
                + "AND detail LIKE '%provider=kakao, client=app%'", Integer.class)).isPositive();

        var tokens = exchange(code, pkce.verifier());
        assertThat(tokens.statusCode()).as(tokens.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(tokens.body(), "$.member.nickname")).isEqualTo("앱SNS새회원");
        String access = JsonPath.read(tokens.body(), "$.tokens.accessToken");
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).isEqualTo(200);
        assertThat(exchange(code, pkce.verifier()).statusCode()).as("a code works once").isEqualTo(401);

        // Linked now: the next app sign-in goes straight back to the app.
        var again = Pkce.create();
        var next = query(startInApp(browser(), "kakao", user, again)).get("code");
        assertThat(exchange(next, again.verifier()).statusCode()).isEqualTo(200);
    }

    @Test
    void aCodeNeedsTheVerifierBehindItsChallengeAndAWrongOneUsesItUp() throws Exception {
        var pkce = Pkce.create();
        var user = new FakeSocialServer.User("appsns-pkce-1", "appsns.pkce@example.com", "앱SNS확인");
        var browser = browser();
        startInApp(browser, "naver", user, pkce);
        var code = query(appAddress(submitForm(browser, "/register/social", "/register/social",
                socialSignUp(user.nickname(), user.email())))).get("code");

        var wrong = exchange(code, Pkce.create().verifier());
        assertThat(wrong.statusCode()).isEqualTo(401);
        assertThat(exchange(code, pkce.verifier()).statusCode()).as("used up by the wrong try").isEqualTo(401);
        assertThat(exchange("unknown-code", pkce.verifier()).statusCode()).isEqualTo(401);
    }

    @Test
    void anAccountWithTheSameEmailIsLinkedWithItsPasswordAndThenSignedInToTheApp() throws Exception {
        var registered = appCall("POST", "/api/v1/auth/register", null, """
                {"username":"appsns-owner","password":"Member!pass1","passwordConfirm":"Member!pass1",
                 "nickname":"앱SNS주인","email":"appsns.owner@example.com","agreeTerms":true,"agreeCollection":true,
                 "over14":true}""");
        assertThat(registered.statusCode()).as(registered.body()).isEqualTo(201);

        var browser = browser();
        var pkce = Pkce.create();
        var user = new FakeSocialServer.User("appsns-owner-g", "appsns.owner@example.com", "구글이름");
        assertThat(startInApp(browser, "google", user, pkce)).endsWith("/login/social/link");
        var linked = appAddress(submitForm(browser, "/login/social/link", "/login/social/link", Map.of("password", "Member!pass1")));
        var tokens = exchange(query(linked).get("code"), pkce.verifier());
        assertThat(tokens.statusCode()).isEqualTo(200);
        assertThat((String) JsonPath.read(tokens.body(), "$.member.username")).isEqualTo("appsns-owner");
    }

    @Test
    void cancellingOrFailingEndsAtTheAppWithTheReason() throws Exception {
        var browser = browser();
        var user = new FakeSocialServer.User("880002", "appsns.cancel@example.com", "앱SNS취소");
        startInApp(browser, "kakao", user, Pkce.create());
        assertThat(appAddress(submitForm(browser, "/register/social", "/login/social/cancel", Map.of())))
                .isEqualTo(CALLBACK + "?error=cancelled");
        // The mark is gone: the web pages behave as before.
        assertThat(location(submitForm(browser, "/login", "/login/social/cancel", Map.of()))).startsWith("/login");
    }

    @Test
    void theStartRefusesAMissingChallengeAndAProviderThatIsNotEnabled() throws Exception {
        assertThat(send(htmlRequest("/app/social/kakao").GET()).statusCode()).isEqualTo(400);
        assertThat(send(htmlRequest("/app/social/kakao?challenge=short").GET()).statusCode()).isEqualTo(400);
        assertThat(send(htmlRequest("/app/social/unknown?challenge=" + Pkce.create().challenge()).GET()).statusCode())
                .isEqualTo(404);
        assertThat(get(browser(), "/login").statusCode()).isEqualTo(200);
    }

    @Test
    void aSignedInMemberLinksAnSnsAccountThroughTheAppsBrowserAndUnlinksIt() throws Exception {
        var registered = appCall("POST", "/api/v1/auth/register", null, """
                {"username":"appsns-linker","password":"Member!pass1","passwordConfirm":"Member!pass1",
                 "nickname":"앱SNS연동","email":"appsns.linker@example.com","agreeTerms":true,"agreeCollection":true,
                 "over14":true}""");
        assertThat(registered.statusCode()).as(registered.body()).isEqualTo(201);
        var token = appToken("appsns-linker", "Member!pass1");

        var ticket = appCall("POST", "/api/v1/me/social/naver/link", token, OWNER);
        assertThat(ticket.statusCode()).as(ticket.body()).isEqualTo(200);
        String path = JsonPath.read(ticket.body(), "$.path");
        assertThat(path).startsWith("/app/social/naver/link?ticket=");

        var browser = browser();
        var asked = get(browser, path);
        assertThat(asked.statusCode()).as(asked.body()).isEqualTo(200);
        assertThat(asked.body()).as("names the app's member").contains("id=\"link-nickname\"", "앱SNS연동");
        assertThat(continuesTo(confirmLink(browser, path))).isEqualTo("/oauth2/authorization/naver");
        PROVIDERS.nextUser("naver", new FakeSocialServer.User("appsns-link-n", "other@example.com", "네이버이름"));
        assertThat(appAddress(providerAnswer(browser, "/oauth2/authorization/naver"))).isEqualTo(CALLBACK + "?linked=true");
        assertThat(location(get(browser, "/my/profile"))).as("the browser is not signed in").contains("/login");

        assertThat(send(htmlRequest(path).GET()).statusCode()).as("a ticket works once").isEqualTo(400);
        var links = appCall("GET", "/api/v1/me/social", token, null);
        List<Boolean> linked = JsonPath.read(links.body(), "$[?(@.provider == 'naver')].linked");
        assertThat(linked).containsExactly(true);

        var unlinked = appCall("DELETE", "/api/v1/me/social/naver", token, OWNER);
        assertThat(unlinked.statusCode()).as(unlinked.body()).isEqualTo(200);
        linked = JsonPath.read(unlinked.body(), "$[?(@.provider == 'naver')].linked");
        assertThat(linked).containsExactly(false);
        assertThat(appCall("POST", "/api/v1/me/social/naver/link", null, OWNER).statusCode()).isEqualTo(401);
    }

    @Test
    void anAccountWithoutAPasswordConfirmsWithItsSnsBeforeANewEmailOrWithdrawing() throws Exception {
        var user = new FakeSocialServer.User("880099", "appsns.reauth@example.com", "앱재확인");
        var pkce = Pkce.create();
        var browser = browser();
        startInApp(browser, "kakao", user, pkce);
        var code = query(appAddress(submitForm(browser, "/register/social", "/register/social",
                socialSignUp(user.nickname(), user.email())))).get("code");
        String token = JsonPath.read(exchange(code, pkce.verifier()).body(), "$.tokens.accessToken");

        var options = appCall("GET", "/api/v1/me/reauth", token, null);
        assertThat(options.statusCode()).as(options.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(options.body(), "$.required")).isTrue();
        assertThat((List<String>) JsonPath.read(options.body(), "$.providers")).containsExactly("kakao");
        assertThat((Boolean) JsonPath.read(options.body(), "$.email")).isFalse();

        var newEmail = "{\"nickname\":\"앱재확인\",\"email\":\"appsns.reauth2@example.com\"%s}";
        var refused = appCall("PUT", "/api/v1/me/profile", token, newEmail.formatted(""));
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
        assertThat(appCall("PUT", "/api/v1/me/profile", token, "{\"nickname\":\"앱재확인2\",\"email\":\"appsns.reauth@example.com\"}")
                .statusCode()).as("a nickname alone needs nothing").isEqualTo(200);

        // Signing in again in the app's browser gives a code; traded here, it becomes a one-time ticket.
        var again = Pkce.create();
        var reauthCode = query(startInApp(browser(), "kakao", user, again)).get("code");
        var ticket = appCall("POST", "/api/v1/me/reauth/sns", token,
                "{\"code\":\"" + reauthCode + "\",\"verifier\":\"" + again.verifier() + "\"}");
        assertThat(ticket.statusCode()).as(ticket.body()).isEqualTo(200);
        String reauthTicket = JsonPath.read(ticket.body(), "$.reauthTicket");
        assertThat((Integer) JsonPath.read(ticket.body(), "$.expiresInSeconds")).isEqualTo(600);
        var saved = appCall("PUT", "/api/v1/me/profile", token, newEmail.formatted(",\"reauthTicket\":\"" + reauthTicket + "\""));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(appCall("DELETE", "/api/v1/me", token, "{\"reauthTicket\":\"" + reauthTicket + "\"}").statusCode())
                .as("a ticket works once").isEqualTo(400);

        // Another member's SNS sign-in is not this member's confirmation.
        var otherPkce = Pkce.create();
        var otherId = userRepository.save(new User("appsns-reauth-x", null)).getId();
        var otherCode = signInCodes.issue(otherId, otherPkce.challenge());
        assertThat(appCall("POST", "/api/v1/me/reauth/sns", token,
                "{\"code\":\"" + otherCode + "\",\"verifier\":\"" + otherPkce.verifier() + "\"}").statusCode()).isEqualTo(400);

        // The generated username too; a name that is refused does not spend the ticket.
        String generated = JsonPath.read(appCall("GET", "/api/v1/me/profile", token, null).body(), "$.profile.username");
        long id = userRepository.findByUsername(generated).orElseThrow().getId();
        var name = "{\"username\":\"%s\",\"reauthTicket\":\"" + tickets.issue(id) + "\"}";
        assertThat(appCall("PUT", "/api/v1/me/username", token, "{\"username\":\"appsns-chosen\"}").statusCode()).isEqualTo(400);
        assertThat(appCall("PUT", "/api/v1/me/username", token, name.formatted("appsns-reauth-x")).statusCode())
                .as("taken").isIn(400, 409);
        var renamed = appCall("PUT", "/api/v1/me/username", token, name.formatted("appsns-chosen"));
        assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(renamed.body(), "$.profile.username")).isEqualTo("appsns-chosen");

        var last = Pkce.create();
        var lastCode = query(startInApp(browser(), "kakao", user, last)).get("code");
        String withdrawTicket = JsonPath.read(appCall("POST", "/api/v1/me/reauth/sns", token,
                "{\"code\":\"" + lastCode + "\",\"verifier\":\"" + last.verifier() + "\"}").body(), "$.reauthTicket");
        assertThat(appCall("DELETE", "/api/v1/me", token, "{\"reauthTicket\":\"" + withdrawTicket + "\"}").statusCode())
                .isEqualTo(204);
    }
}
