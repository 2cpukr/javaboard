package com.javaboard.controller.app;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.support.AppSocialWebTest;
import com.javaboard.support.FakeSocialServer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The ticket an unfinished SNS sign-up comes to the app with ({@code javaboard://auth?signup=...}) is nothing by itself:
 * another app may catch the address, so it needs the verifier of the app that started. It opens neither the site nor what
 * waits in a browser, runs out, is over with the sign-up, and the answers tell nothing about a member whose address an
 * SNS account only claims. Provider ids and usernames start with "apptick".
 */
class AppSocialSignupSecurityTest extends AppSocialWebTest {

    private static FakeSocialServer.User person(String id, String nickname) {
        return new FakeSocialServer.User(id, id + "@example.com", nickname);
    }

    private static String sessionId(HttpClient browser) {
        return ((CookieManager) browser.cookieHandler().orElseThrow()).getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("SESSION")).findFirst()
                .map(cookie -> new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8)).orElseThrow();
    }

    private void assertNoTicket(String ticket, String verifier) throws Exception {
        for (var refused : List.of(waiting(ticket, verifier), signUp(ticket, verifier, "표도둑", "apptick-thief@example.com"),
                link(ticket, verifier, "Member!pass1"))) {
            assertThat(refused.statusCode()).as(refused.body()).isEqualTo(401);
            assertThat(refused.body()).contains("SNS 로그인이 만료되었습니다.").doesNotContain("apptick");
        }
    }

    @Test
    void anotherAppWithTheTicketGetsNothingAndTheOwnOneStillSignsUp() throws Exception {
        var pkce = Pkce.create();
        var ticket = ticket("naver", person("apptick-n1", "표주인"), pkce);
        assertNoTicket(ticket, Pkce.create().verifier());
        assertNoTicket(ticket, pkce.challenge());
        assertThat(appCall("POST", WAITING, null, "{\"ticket\":\"" + ticket + "\"}").statusCode()).as("no verifier").isEqualTo(400);
        assertThat(links("apptick-n1")).isZero();

        assertThat(signUp(ticket, pkce.verifier(), "표주인", "apptick-n1@example.com").statusCode()).isEqualTo(201);
        assertNoTicket(ticket, pkce.verifier());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE SESSION_ID = ?", Integer.class, ticket))
                .as("nothing of the SNS account stays behind").isZero();
    }

    @Test
    void aTicketAndABrowsersSessionAreNotEachOther() throws Exception {
        var pkce = Pkce.create();
        var web = browser();
        assertThat(signInWith(web, "google", person("apptick-g1", "웹가입중"))).isEqualTo("/register/social");
        assertNoTicket(sessionId(web), pkce.verifier());
        assertNoTicket("unknown-ticket", pkce.verifier());

        var ticket = ticket("google", person("apptick-g2", "앱가입중"), pkce);
        var cookie = "SESSION=" + Base64.getEncoder().encodeToString(ticket.getBytes(StandardCharsets.UTF_8));
        var asSession = send(htmlRequest("/register/social").header("Cookie", cookie).GET());
        assertThat(location(asSession)).as("no sign-up waits for this browser").isEqualTo("/login?error=social-expired");
        assertThat(location(send(htmlRequest("/my/profile").header("Cookie", cookie).GET()))).contains("/login");
        assertThat(waiting(ticket, pkce.verifier()).statusCode()).isEqualTo(200);
    }

    @Test
    void aTicketRunsOutWithTheAdministratorsWaitingTimeHoweverOftenItIsAsked() throws Exception {
        var pkce = Pkce.create();
        var ticket = ticket("kakao", person("77001", "표늦은이"), pkce);
        var before = lastAccess(ticket);
        assertThat(waiting(ticket, pkce.verifier()).statusCode()).isEqualTo(200);
        assertThat(lastAccess(ticket)).as("asking does not make it longer").isEqualTo(before);

        jdbcTemplate.update("UPDATE SPRING_SESSION SET LAST_ACCESS_TIME = ? WHERE SESSION_ID = ?",
                before - Duration.ofMinutes(31).toMillis(), ticket);
        assertNoTicket(ticket, pkce.verifier());
    }

    private long lastAccess(String ticket) {
        return jdbcTemplate.queryForObject("SELECT LAST_ACCESS_TIME FROM SPRING_SESSION WHERE SESSION_ID = ?", Long.class, ticket);
    }

    @Test
    void twoTicketsOfOneSnsAccountMakeOneMember() throws Exception {
        var first = Pkce.create();
        var second = Pkce.create();
        var user = person("apptick-n2", "표두장");
        var one = ticket("naver", user, first);
        var two = ticket("naver", user, second);
        assertThat(signUp(one, first.verifier(), "표두장", "apptick-n2@example.com").statusCode()).isEqualTo(201);
        assertThat(signUp(two, second.verifier(), "표두장2", "apptick-n2b@example.com").statusCode()).isEqualTo(409);
        assertThat(links("apptick-n2")).isEqualTo(1);
    }

    @Test
    void anUnverifiedSnsEmailShowsNeitherTheUsernameNorThatItIsAnAdministrator() throws Exception {
        member("apptick-victim", "표피해자");
        members().admin("apptick-boss", "Member!pass1", AdminRole.SUPER_ADMIN);
        members().nickname("apptick-boss", "표대장");
        jdbcTemplate.update("UPDATE user_profiles SET email = 'apptick-boss@example.com' WHERE user_id = ?", members().id("apptick-boss"));
        for (var owner : List.of("apptick-victim", "apptick-boss")) {
            var pkce = Pkce.create();
            var id = owner + "-n";
            var ticket = ticket("naver", new FakeSocialServer.User(id, owner + "@example.com", "공격자"), pkce);
            var screen = waiting(ticket, pkce.verifier());
            assertThat(screen.body()).as(owner).doesNotContain("app**", owner);
            Map<String, Object> account = JsonPath.read(screen.body(), "$.account");
            assertThat(account).as(owner).containsEntry("username", null).containsEntry("refusal", null);

            HttpResponse<String> wrong = link(ticket, pkce.verifier(), "Wrong!pass9");
            assertThat(wrong.statusCode()).as(owner).isEqualTo(400);
            assertThat(wrong.body()).contains("비밀번호가 올바르지 않습니다.").doesNotContain("관리자");
        }
        var pkce = Pkce.create();
        var ticket = ticket("naver", new FakeSocialServer.User("apptick-boss-n", "apptick-boss@example.com", "공격자"), pkce);
        assertThat(link(ticket, pkce.verifier(), "Member!pass1").statusCode()).as("not even with the password").isEqualTo(403);
        assertThat(links("apptick-boss-n")).isZero();
    }
}
