package com.javaboard.controller.app;

import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.app.AppReauthTickets;
import com.javaboard.service.app.AppSettings;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.support.AppSocialWebTest;
import com.javaboard.support.FakeSocialServer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SNS sign-in and sign-up started by the member app in its browser ({@code /app/social/<provider>}): from the provider the
 * browser goes straight to the app's address, with a one-time code for a member, which the app trades with its PKCE
 * verifier for tokens, or with a ticket for an SNS account without one, which the app signs up or links on its own
 * screens. Provider ids and emails start with "appsns". What a ticket must not do is in {@code AppSocialSignupSecurityTest}.
 */
class AppSocialSignInTest extends AppSocialWebTest {

    private static final String OWNER = "{\"password\":\"Member!pass1\"}";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AppSignInCodeService signInCodes;

    @Autowired
    private AppReauthTickets tickets;

    /** Presses the button of the page that asks before linking. */
    private HttpResponse<String> confirmLink(HttpClient browser, String path) throws Exception {
        return submitForm(browser, path, path.substring(0, path.indexOf('?')),
                Map.of("ticket", URLDecoder.decode(path.substring(path.indexOf('=') + 1), StandardCharsets.UTF_8)));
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
    void anAndroidBrowserIsToldTheOneAppToOpen() throws Exception {
        siteSettings().set(AppSettings.ANDROID_PACKAGE_KEY, "kr.example.board");
        try {
            var user = new FakeSocialServer.User("880031", "appsns.android@example.com", "앱SNS안드");
            var address = startInApp(browser(), "kakao", user, Pkce.create());
            assertThat(address).startsWith("intent://auth?signup=").endsWith("#Intent;scheme=javaboard;package=kr.example.board;end");
        } finally {
            siteSettings().set(AppSettings.ANDROID_PACKAGE_KEY, "");
        }
    }

    @Test
    void aNewUserComesStraightBackAndSignsUpOnTheAppsScreen() throws Exception {
        var browser = browser();
        var pkce = Pkce.create();
        var user = new FakeSocialServer.User("880001", "appsns.new@example.com", "앱SNS새회원");
        var address = startInApp(browser, "kakao", user, pkce);
        assertThat(address).as("the address tells nothing about the person").doesNotContain("880001", "appsns", "SNS");
        var ticket = query(address).get("signup");
        assertThat(location(get(browser, "/my/profile"))).as("the browser is not signed in").contains("/login");
        assertThat(location(get(browser, "/register/social"))).as("nothing waits on the web").isEqualTo("/login?error=social-expired");

        var screen = waiting(ticket, pkce.verifier());
        assertThat(screen.statusCode()).as(screen.body()).isEqualTo(200);
        Map<String, Object> shown = JsonPath.read(screen.body(), "$");
        assertThat(shown).containsEntry("provider", "카카오").containsEntry("nickname", "앱SNS새회원")
                .containsEntry("email", "appsns.new@example.com").containsEntry("account", null);

        // A refused form tells why at each box, and the ticket stays good for the corrected one.
        var refused = appCall("POST", REGISTER, null, signUpBody(ticket, pkce.verifier(), "", "not-an-email")
                .replace("\"over14\":true", "\"over14\":false").replace("\"agreeTerms\":true", "\"agreeTerms\":false"));
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
        Map<String, List<String>> errors = JsonPath.read(refused.body(), "$.errors");
        assertThat(errors).containsOnlyKeys("nickname", "email", "agreeTerms", "over14");
        assertThat(errors.get("over14")).containsExactly("만 14세 이상만 가입할 수 있습니다.");

        var done = signUp(ticket, pkce.verifier(), "앱SNS새회원", "appsns.new@example.com");
        assertThat(done.statusCode()).as(done.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(done.body(), "$.member.nickname")).isEqualTo("앱SNS새회원");
        assertThat((Object) JsonPath.read(done.body(), "$.member.emailVerification")).as("nothing left to do").isNull();
        String access = JsonPath.read(done.body(), "$.tokens.accessToken");
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs a JOIN user_oauth_accounts o ON o.user_id = a.user_id "
                + "WHERE a.action = 'SOCIAL_LOGIN_SUCCESS' AND a.detail LIKE '%provider=kakao, client=app%' AND o.provider_user_id = '880001'",
                Integer.class)).as("recorded once, as an SNS sign-in of the app").isEqualTo(1);

        // A member now: the next sign-in comes back with a code, good once.
        var again = Pkce.create();
        var code = query(startInApp(browser(), "kakao", user, again)).get("code");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_sign_in_codes WHERE code_hash = ?",
                Integer.class, code)).as("only the hash is kept").isZero();
        var tokens = exchange(code, again.verifier());
        assertThat(tokens.statusCode()).as(tokens.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(tokens.body(), "$.member.nickname")).isEqualTo("앱SNS새회원");
        assertThat(exchange(code, again.verifier()).statusCode()).as("a code works once").isEqualTo(401);
    }

    @Test
    void aCodeNeedsTheVerifierBehindItsChallengeAndAWrongOneUsesItUp() throws Exception {
        var user = new FakeSocialServer.User("appsns-pkce-1", "appsns.pkce@example.com", "앱SNS확인");
        signedUp("naver", user);
        var pkce = Pkce.create();
        var code = query(startInApp(browser(), "naver", user, pkce)).get("code");

        var wrong = exchange(code, Pkce.create().verifier());
        assertThat(wrong.statusCode()).isEqualTo(401);
        assertThat(exchange(code, pkce.verifier()).statusCode()).as("used up by the wrong try").isEqualTo(401);
        assertThat(exchange("unknown-code", pkce.verifier()).statusCode()).isEqualTo(401);
    }

    @Test
    void anAccountWithTheSameEmailIsLinkedWithItsPasswordOnTheAppsScreen() throws Exception {
        member("appsns.owner", "앱SNS주인");
        var user = new FakeSocialServer.User("appsns-owner-g", "appsns.owner@example.com", "구글이름");
        var pkce = Pkce.create();
        var ticket = ticket("google", user, pkce);
        Map<String, Object> shown = JsonPath.read(waiting(ticket, pkce.verifier()).body(), "$");
        assertThat(shown).containsEntry("provider", "구글").containsEntry("email", null).containsEntry("nickname", "구글이름");
        assertThat((Map<String, Object>) shown.get("account")).containsEntry("username", "app*********").containsEntry("refusal", null);

        var wrong = link(ticket, pkce.verifier(), "Wrong!pass9");
        assertThat(wrong.statusCode()).as(wrong.body()).isEqualTo(400);
        assertThat((List<String>) JsonPath.read(wrong.body(), "$.errors.password")).hasSize(1);
        assertThat(lastAudit("LOGIN_FAILURE")).containsEntry("path", LINK).containsEntry("detail", "BAD_CREDENTIALS");

        var linked = link(ticket, pkce.verifier(), "Member!pass1");
        assertThat(linked.statusCode()).as(linked.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(linked.body(), "$.member.username")).isEqualTo("appsns.owner");
        assertThat(query(startInApp(browser(), "google", user, Pkce.create()))).containsOnlyKeys("code");
    }

    @Test
    void anAccountThatCannotBeLinkedTellsWhyAndAnotherEmailSignsUp() throws Exception {
        signedUp("kakao", new FakeSocialServer.User("880003", "appsns.nopass@example.com", "앱SNS비번없음"));
        var pkce = Pkce.create();
        var ticket = ticket("google", new FakeSocialServer.User("appsns-nopass-g", "appsns.nopass@example.com", "앱SNS비번없음"), pkce);
        Map<String, Object> shown = JsonPath.read(waiting(ticket, pkce.verifier()).body(), "$");
        assertThat((String) ((Map<String, Object>) shown.get("account")).get("refusal")).startsWith("이 계정은 비밀번호가 없습니다.");
        assertThat(shown).as("taken").containsEntry("nickname", null).containsEntry("email", null);
        assertThat(link(ticket, pkce.verifier(), "Member!pass1").statusCode()).isEqualTo(400);

        var other = signUp(ticket, pkce.verifier(), "앱SNS다른메일", "appsns.other@example.com");
        assertThat(other.statusCode()).as(other.body()).isEqualTo(201);
    }

    @Test
    void aFailedOrRefusedSignInEndsAtTheAppWithTheReason() throws Exception {
        PROVIDERS.nextError("kakao", "access_denied");
        assertThat(startInApp(browser(), "kakao", Pkce.create())).isEqualTo(CALLBACK + "?error=social");

        var user = new FakeSocialServer.User("880002", "appsns.blocked@example.com", "앱SNS막힘");
        signedUp("kakao", user);
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE id = (SELECT user_id FROM user_oauth_accounts WHERE provider_user_id = '880002')");
        assertThat(startInApp(browser(), "kakao", user, Pkce.create())).isEqualTo(CALLBACK + "?error=social-unavailable");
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
        member("appsns-linker", "앱SNS연동");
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

    /** The app opens the phone's own browser, where the member may be signed in on the site. */
    @Test
    void whoeverIsSignedInOnTheSiteInThatBrowserStaysSoWhateverTheAppDoes() throws Exception {
        member("appsns-web", "앱과웹");
        var browser = browser();
        loginMember(browser, "appsns-web", "Member!pass1");
        var other = new FakeSocialServer.User("appsns-web-n", "appsns.web@example.com", "앱쪽회원");
        assertThat(query(startInApp(browser, "naver", other, Pkce.create()))).containsOnlyKeys("signup");
        assertThat(get(browser, "/my/profile").body()).contains("앱과웹");

        var token = appToken("appsns-web", "Member!pass1");
        String path = JsonPath.read(appCall("POST", "/api/v1/me/social/naver/link", token, OWNER).body(), "$.path");
        confirmLink(browser, path);
        PROVIDERS.nextUser("naver", other);
        assertThat(appAddress(providerAnswer(browser, "/oauth2/authorization/naver"))).isEqualTo(CALLBACK + "?linked=true");
        assertThat(query(startInApp(browser, "naver", other, Pkce.create()))).containsOnlyKeys("code");
        assertThat(get(browser, "/my/profile").body()).contains("앱과웹");
    }

    @Test
    void anAccountWithoutAPasswordConfirmsWithItsSnsBeforeANewEmailOrWithdrawing() throws Exception {
        var user = new FakeSocialServer.User("880099", "appsns.reauth@example.com", "앱재확인");
        var token = signedUp("kakao", user);

        var options = appCall("GET", "/api/v1/me/reauth", token, null);
        assertThat(options.statusCode()).as(options.body()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(options.body(), "$.required")).isTrue();
        assertThat((List<String>) JsonPath.read(options.body(), "$.providers")).containsExactly("kakao");
        assertThat((Boolean) JsonPath.read(options.body(), "$.email")).isFalse();

        var newEmail = "{\"nickname\":\"앱재확인2\",\"email\":\"appsns.reauth2@example.com\"%s}";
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
        var otherCode = signInCodes.issue(otherId, "naver", otherPkce.challenge());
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
