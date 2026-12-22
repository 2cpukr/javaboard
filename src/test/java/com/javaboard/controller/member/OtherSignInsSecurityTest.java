package com.javaboard.controller.member;

import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "다른 기기 모두 로그아웃" on 마이페이지 ends the member's other browsers and the app, keeps the browser it was pressed in
 * and leaves other members alone. Usernames start with "others-".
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

        var answer = submitForm(here, "/my/profile", END, Map.of());
        assertThat(location(answer)).endsWith("/my/profile?othersSignedOut#sign-in-history");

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
    void withoutThePagesTokenNothingEnds() throws Exception {
        members().member("others-forged", PASSWORD, "다른기기위조");
        var here = signedIn("others-forged");
        var elsewhere = signedIn("others-forged");
        assertThat(postForm(here, END, Map.of("_csrf", "made-up")).statusCode()).isNotEqualTo(200);
        assertThat(home(elsewhere)).isEqualTo(200);
    }
}
