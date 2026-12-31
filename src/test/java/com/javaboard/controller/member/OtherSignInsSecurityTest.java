package com.javaboard.controller.member;

import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "다른 기기 모두 로그아웃" on 로그인 기록 ends the member's other browsers and the app, keeps the browser it was pressed in
 * and leaves other members alone; so does a changed username, on the web and in the app. Usernames start with "others-".
 */
class OtherSignInsSecurityTest extends WebIntegrationTest {

    private static final String PASSWORD = "Others!pass1";
    private static final String END = "/my/sign-ins/end-others";

    private HttpClient signedIn(String username) throws Exception {
        var browser = browser();
        loginMember(browser, username, PASSWORD);
        return browser;
    }

    private int home(HttpClient browser) throws Exception {
        return get(browser, "/my/profile").statusCode();
    }

    @Test
    void onlyTheBrowserInUseStaysSignedIn() throws Exception {
        members().member("others-owner", PASSWORD, "다른기기주인");
        members().member("others-friend", PASSWORD, "다른기기친구");
        var here = signedIn("others-owner");
        var elsewhere = signedIn("others-owner");
        var friend = signedIn("others-friend");
        var app = appSignIn("others-owner", PASSWORD).body();
        String access = JsonPath.read(app, "$.tokens.accessToken");
        String refresh = JsonPath.read(app, "$.tokens.refreshToken");
        assertThat(home(elsewhere)).isEqualTo(200);

        var answer = submitForm(here, "/my/sign-ins", END, Map.of());
        assertThat(location(answer)).endsWith("/my/sign-ins?othersSignedOut");
        assertThat(get(here, location(answer)).body()).contains("다른 기기를 모두 로그아웃했습니다.");

        assertThat(home(here)).isEqualTo(200);
        assertThat(home(friend)).isEqualTo(200);
        assertThat(home(elsewhere)).as("sent to the login page").isEqualTo(302);
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).isEqualTo(401);
        assertThat(appCall("POST", "/api/v1/auth/refresh", null, "{\"refreshToken\":\"" + refresh + "\"}").statusCode())
                .isEqualTo(401);
        assertThat(lastAudit("MEMBER_SIGN_OUT_OTHERS").get("detail").toString()).contains("others-owner");
        assertThat(home(signedIn("others-owner"))).as("signing in again works").isEqualTo(200);
    }

    @Test
    void aUsernameChangedOnTheWebOrInTheAppEndsTheBrowsersUnderTheOldName() throws Exception {
        members().member("others-web", PASSWORD, "아이디웹");
        members().member("others-app", PASSWORD, "아이디앱");
        jdbcTemplate.update("UPDATE users SET username_generated = TRUE WHERE username IN ('others-web', 'others-app')");

        var here = signedIn("others-web");
        var elsewhere = signedIn("others-web");
        var change = Map.of("username", "others-web2", "currentPassword", PASSWORD);
        assertThat(location(submitForm(here, "/my/profile", "/my/username", change))).isEqualTo("/my/profile?saved");
        assertThat(get(here, "/my/profile").body()).as("only once").contains("id=\"my-username\"", ">others-web2<").doesNotContain("id=\"row-username\"");
        assertThat(home(here)).as("the browser it was changed in").isEqualTo(200);
        assertThat(home(elsewhere)).isEqualTo(302);

        var browser = signedIn("others-app");
        var bystander = signedIn("others-web2");
        String access = JsonPath.read(appSignIn("others-app", PASSWORD).body(), "$.tokens.accessToken");
        assertThat(appCall("PUT", "/api/v1/me/username", access,
                "{\"username\":\"others-app2\",\"password\":\"" + PASSWORD + "\"}").statusCode()).isEqualTo(200);
        assertThat(home(browser)).isEqualTo(302);
        assertThat(home(bystander)).as("another member").isEqualTo(200);
        assertThat(appCall("GET", "/api/v1/me", access, null).statusCode()).as("the app it was changed in").isEqualTo(200);
    }

    @Test
    void withoutThePagesTokenNothingEnds() throws Exception {
        members().member("others-forged", PASSWORD, "다른기기위조");
        var here = signedIn("others-forged");
        var elsewhere = signedIn("others-forged");
        assertThat(postForm(here, END, Map.of("_csrf", "made-up")).statusCode()).isNotEqualTo(200);
        assertThat(home(elsewhere)).isEqualTo(200);
    }

    @Test
    void fromTheAppOnlyThatAppStaysSignedIn() throws Exception {
        members().member("others-phone", PASSWORD, "다른기기폰");
        members().member("others-mate", PASSWORD, "다른기기짝");
        var browser = signedIn("others-phone");
        var friend = signedIn("others-mate");
        String here = JsonPath.read(appSignIn("others-phone", PASSWORD).body(), "$.tokens.accessToken");
        String tablet = JsonPath.read(appSignIn("others-phone", PASSWORD).body(), "$.tokens.accessToken");
        var path = "/api/v1/me/sign-ins/end-others";
        assertThat(appCall("POST", path, null, null).statusCode()).as("signed in only").isEqualTo(401);

        assertThat(appCall("POST", path, here, null).statusCode()).isEqualTo(204);

        assertThat(appCall("GET", "/api/v1/me", here, null).statusCode()).as("the app in use").isEqualTo(200);
        assertThat(appCall("GET", "/api/v1/me", tablet, null).statusCode()).as("another app").isEqualTo(401);
        assertThat(home(browser)).as("a browser").isEqualTo(302);
        assertThat(home(friend)).as("another member").isEqualTo(200);
        assertThat(lastAudit("MEMBER_SIGN_OUT_OTHERS").get("detail").toString()).contains("others-phone");
    }
}
