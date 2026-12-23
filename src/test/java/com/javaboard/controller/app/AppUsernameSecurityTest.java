package com.javaboard.controller.app;

import com.javaboard.service.member.MemberAccountRules;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Replacing the username generated at SNS sign-up in the app asks who the member is once more, as the web does: a
 * stolen sign-in is not enough (an account without a password: AppSocialSignInTest). Usernames start with "appun-".
 */
class AppUsernameSecurityTest extends WebIntegrationTest {

    private static final String PASSWORD = "Member!pass1";
    private static final String PATH = "/api/v1/me/username";

    private String generated(String username, String nickname) throws Exception {
        members().member(username, PASSWORD, nickname);
        jdbcTemplate.update("UPDATE users SET username_generated = TRUE WHERE username = ?", username);
        return appToken(username, PASSWORD);
    }

    private int named(String username) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE username = ?", Integer.class, username);
    }

    @Test
    void theSignInAloneDoesNotChangeTheUsername() throws Exception {
        var token = generated("appun-first", "앱아이디하나");
        for (var proof : List.of("", ",\"password\":\"Wrong!pass9\"", ",\"reauthTicket\":\"made-up\"")) {
            assertThat(appCall("PUT", PATH, token, "{\"username\":\"appun-first2\"" + proof + "}").statusCode())
                    .as(proof).isEqualTo(400);
        }
        assertThat(named("appun-first2")).isZero();
        assertThat(appCall("PUT", PATH, token, "{\"username\":\"appun-first2\",\"password\":\"" + PASSWORD + "\"}").statusCode())
                .isEqualTo(200);
        assertThat(named("appun-first2")).isEqualTo(1);
    }

    /** A nickname is shown to everyone: a new username that reads like it would be known at once. */
    @Test
    void aUsernameLikeTheNicknameIsRefused() throws Exception {
        var token = generated("appun-like", "Appun Same");
        var answer = appCall("PUT", PATH, token, "{\"username\":\"appunsame\",\"password\":\"" + PASSWORD + "\"}");
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(400);
        assertThat(answer.body()).contains(MemberAccountRules.USERNAME_IS_NICKNAME);
        assertThat(named("appunsame")).isZero();
    }

    private HttpResponse<String> change(String token, String username) throws Exception {
        return appCall("PUT", PATH, token, "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}");
    }

    /** Each "already taken" tells that an account exists, so only so many are given (user decision 2026-12-23). */
    @Test
    void namingTakenUsernamesTooOftenStopsTheChangeForThatMember() throws Exception {
        var token = generated("appun-asker", "앱아이디묻는이");
        var other = generated("appun-bystander", "앱아이디구경");
        for (int i = 0; i < 10; i++) {
            assertThat(change(token, "appun-bystander").statusCode()).as("try " + i).isEqualTo(409);
        }

        for (var username : List.of("appun-bystander", "appun-free-name")) {
            var refused = change(token, username);
            assertThat(refused.statusCode()).as(username).isEqualTo(429);
            assertThat(refused.body()).contains("지금은 아이디를 바꿀 수 없습니다.").doesNotContain("이미 사용 중인 아이디입니다.");
        }
        var web = browser();
        loginMember(web, "appun-asker", PASSWORD);
        confirmIdentity(web, PASSWORD);
        assertThat(submitForm(web, "/my/profile/edit", "/my/username", Map.of("username", "appun-free-name")).body())
                .as("the web counts with the app").contains("지금은 아이디를 바꿀 수 없습니다.");
        assertThat(named("appun-free-name")).isZero();
        assertThat(change(other, "appun-moved").statusCode()).as("another member").isEqualTo(200);
    }

    @Test
    void theDaysCountStopsSlowAskingToo() throws Exception {
        siteSettings().set("login.username_taken_daily_max", "3");
        siteSettings().set("login.username_taken_lock_hours", "2");
        try {
            var token = generated("appun-slow", "앱아이디느린이");
            generated("appun-there", "앱아이디있는이");
            for (int i = 0; i < 3; i++) {
                assertThat(change(token, "appun-there").statusCode()).isEqualTo(409);
            }
            assertThat(change(token, "appun-free-slow").statusCode()).isEqualTo(429);
        } finally {
            siteSettings().set("login.username_taken_daily_max", "20");
            siteSettings().set("login.username_taken_lock_hours", "24");
        }
    }
}
