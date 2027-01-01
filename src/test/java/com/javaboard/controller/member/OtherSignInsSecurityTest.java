package com.javaboard.controller.member;

import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "다른 기기 모두 로그아웃" of an app ends the member's browsers and other apps, keeps the app it was pressed in and leaves
 * other members alone; so does a changed username with the browsers, on the web and in the app. Usernames start with "others-".
 */
class OtherSignInsSecurityTest extends WebIntegrationTest {

    private static final String PASSWORD = "Others!pass1";

    private HttpClient signedIn(String username) throws Exception {
        var browser = browser();
        loginMember(browser, username, PASSWORD);
        return browser;
    }

    private int home(HttpClient browser) throws Exception {
        return get(browser, "/my/profile").statusCode();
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
        var key = Pattern.compile("name=\"device\" value=\"([^\"]+)\"").matcher(get(here, "/my/sign-ins").body());
        assertThat(key.find()).as("the other browser").isTrue();
        assertThat(postForm(here, "/my/sign-ins/end", Map.of("_csrf", "made-up", "device", key.group(1))).statusCode())
                .isNotEqualTo(200);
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
