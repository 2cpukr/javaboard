package com.javaboard.controller.app;

import com.javaboard.support.SocialWebTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A copied refresh token does not keep a thief signed in: when a used one comes again, the whole sign-in ends and the
 * member finds it among their sign-ins. Usernames start with "appreuse".
 */
class AppTokenReuseSecurityTest extends SocialWebTest {

    private record Tokens(String access, String refresh) {
    }

    private Tokens member(String username) throws Exception {
        var registered = appCall("POST", "/api/v1/auth/register", null, """
                {"username":"%s","password":"Member!pass1","passwordConfirm":"Member!pass1","nickname":"%s-nick",
                 "email":"%s@example.com","agreeTerms":true,"agreeCollection":true,"over14":true}"""
                .formatted(username, username, username));
        assertThat(registered.statusCode()).as(registered.body()).isEqualTo(201);
        return new Tokens(JsonPath.read(registered.body(), "$.tokens.accessToken"),
                JsonPath.read(registered.body(), "$.tokens.refreshToken"));
    }

    private Tokens refreshed(String refreshToken) throws Exception {
        var answer = refresh(refreshToken);
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
        return new Tokens(JsonPath.read(answer.body(), "$.accessToken"), JsonPath.read(answer.body(), "$.refreshToken"));
    }

    private HttpResponse<String> refresh(String refreshToken) throws Exception {
        return appCall("POST", "/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + refreshToken + "\"}");
    }

    private int me(Tokens tokens) throws Exception {
        return appCall("GET", "/api/v1/me", tokens.access(), null).statusCode();
    }

    /** As if the member's tokens last changed a while ago. */
    private void aWhileAgo(String username) {
        jdbcTemplate.update("UPDATE app_sessions SET refreshed_at = ? WHERE user_id = (SELECT id FROM users WHERE username = ?)",
                Timestamp.from(Instant.now().minus(Duration.ofDays(1))), username);
    }

    private int reuses(String username) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs l JOIN users u ON u.id = l.user_id "
                + "WHERE u.username = ? AND l.action = 'LOGIN_FAILURE' AND l.detail = 'REFRESH_TOKEN_REUSED'", Integer.class, username);
    }

    @Test
    void theMembersUsedTokenEndsTheThiefsSignInEvenAfterManyRefreshes() throws Exception {
        var stolen = member("appreuse-owner");
        var thief = stolen;
        for (int i = 0; i < 3; i++) {
            thief = refreshed(thief.refresh());
        }
        assertThat(me(thief)).isEqualTo(200);
        aWhileAgo("appreuse-owner");

        assertThat(refresh(stolen.refresh()).statusCode()).isEqualTo(401);
        assertThat(me(thief)).isEqualTo(401);
        assertThat(refresh(thief.refresh()).statusCode()).isEqualTo(401);
        assertThat(reuses("appreuse-owner")).isEqualTo(1);
        var again = appCall("POST", "/api/v1/auth/login", null, "{\"username\":\"appreuse-owner\",\"password\":\"Member!pass1\"}");
        assertThat(appCall("GET", "/api/v1/me/sign-ins", JsonPath.read(again.body(), "$.tokens.accessToken"), null).body())
                .contains("로그인이 두 곳에서 쓰여 끊음");
    }

    @Test
    void theThiefsUsedTokenEndsTheSignInToo() throws Exception {
        var stolen = member("appreuse-late");
        var owner = refreshed(stolen.refresh());
        aWhileAgo("appreuse-late");
        assertThat(refresh(stolen.refresh()).statusCode()).isEqualTo(401);
        assertThat(me(owner)).isEqualTo(401);
    }

    @Test
    void twoRefreshesAtTheSameMomentKeepTheSignIn() throws Exception {
        var first = member("appreuse-twice");
        var renewed = refreshed(first.refresh());
        assertThat(refresh(first.refresh()).statusCode()).isEqualTo(401);
        assertThat(me(renewed)).isEqualTo(200);
        assertThat(reuses("appreuse-twice")).isZero();
    }

    @Test
    void aMadeUpTokenAndAnotherSignInEndNothing() throws Exception {
        var phone = member("appreuse-two");
        aWhileAgo("appreuse-two");
        assertThat(refresh("made-up.token").statusCode()).isEqualTo(401);
        assertThat(refresh(".").statusCode()).isEqualTo(401);
        assertThat(me(phone)).isEqualTo(200);
        assertThat(reuses("appreuse-two")).isZero();
    }
}
