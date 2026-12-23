package com.javaboard.controller.app;

import com.javaboard.service.member.MemberAccountRules;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.List;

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
}
