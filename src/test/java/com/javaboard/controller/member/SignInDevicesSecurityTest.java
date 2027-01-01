package com.javaboard.controller.member;

import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 로그인한 기기 on 로그인 기록 and in the app: every browser and app signed in now, the one in use marked, and 로그아웃 for one
 * of them that leaves the rest, other members' and the one in use alone. Usernames start with "devices-".
 */
class SignInDevicesSecurityTest extends WebIntegrationTest {

    private static final String PASSWORD = "Devices!pass1";
    private static final String PAGE = "/my/sign-ins";
    private static final String END = "/my/sign-ins/end";
    private static final Pattern KEY = Pattern.compile("name=\"device\" value=\"([^\"]+)\"");

    private HttpClient signedIn(String username) throws Exception {
        var browser = browser();
        loginMember(browser, username, PASSWORD);
        return browser;
    }

    private String app(String username) throws Exception {
        return JsonPath.read(appSignIn(username, PASSWORD).body(), "$.tokens.accessToken");
    }

    /** The devices the page offers to sign out, in its order. */
    private List<String> others(HttpClient browser) throws Exception {
        return KEY.matcher(get(browser, PAGE).body()).results().map(found -> found.group(1)).toList();
    }

    private int home(HttpClient browser) throws Exception {
        return get(browser, "/my/profile").statusCode();
    }

    private int me(String token) throws Exception {
        return appCall("GET", "/api/v1/me", token, null).statusCode();
    }

    @Test
    void oneDeviceIsSignedOutAndTheRestStay() throws Exception {
        members().member("devices-owner", PASSWORD, "기기주인");
        var here = signedIn("devices-owner");
        assertThat(get(here, PAGE).body()).contains("로그인한 기기", ">1대<", "지금 이 기기")
                .as("nothing else to sign out").doesNotContain("end-other-sign-ins", "name=\"device\"");
        var elsewhere = signedIn("devices-owner");
        var web = others(here).getFirst();
        var phone = app("devices-owner");
        var both = others(here);
        assertThat(both).hasSize(2).contains(web);
        var app = both.stream().filter(key -> !key.equals(web)).findFirst().orElseThrow();
        assertThat(get(here, PAGE).body()).contains(">3대<", "127.0.0.1");

        var answer = submitForm(here, PAGE, END, Map.of("device", web));
        assertThat(location(answer)).endsWith("/my/sign-ins?signedOut");
        assertThat(get(here, location(answer)).body()).contains("로그아웃했습니다.", ">2대<");
        assertThat(home(elsewhere)).as("sent to the login page").isEqualTo(302);
        assertThat(home(here)).isEqualTo(200);
        assertThat(me(phone)).isEqualTo(200);
        assertThat(lastAudit("MEMBER_SIGN_OUT_DEVICE").get("detail").toString()).contains("devices-owner", "device=");

        assertThat(location(submitForm(here, PAGE, END, Map.of("device", web)))).as("ended already").endsWith("?gone");
        assertThat(location(submitForm(here, PAGE, END, Map.of("device", app)))).endsWith("?signedOut");
        assertThat(me(phone)).isEqualTo(401);
    }

    /** The browser in use is always there, also when its session is not found by the username any more. */
    @Test
    void theDeviceInUseIsListedWhateverTheLookUpSays() throws Exception {
        members().member("devices-renamed", PASSWORD, "기기이름바뀜");
        var here = signedIn("devices-renamed");
        jdbcTemplate.update("UPDATE users SET username = 'devices-renamed2' WHERE username = 'devices-renamed'");
        assertThat(get(here, PAGE).body()).contains("로그인한 기기", ">1대<", "지금 이 기기").doesNotContain("name=\"device\"");
        assertThat(get(here, "/my/profile").body()).contains("class=\"my-device-here\"");
    }

    @Test
    void anotherMembersDeviceAndTheOneInUseAreNotEnded() throws Exception {
        members().member("devices-mine", PASSWORD, "기기내것");
        members().member("devices-theirs", PASSWORD, "기기남의것");
        var mine = signedIn("devices-mine");
        app("devices-mine");
        var theirs = signedIn("devices-theirs");
        var theirPhone = app("devices-theirs");
        var theirSecond = signedIn("devices-theirs");
        for (var key : others(theirs)) {
            assertThat(location(submitForm(mine, PAGE, END, Map.of("device", key)))).endsWith("?gone");
        }
        for (var key : others(theirSecond)) {
            assertThat(location(submitForm(mine, PAGE, END, Map.of("device", key)))).endsWith("?gone");
        }
        assertThat(home(theirs)).isEqualTo(200);
        assertThat(home(theirSecond)).isEqualTo(200);
        assertThat(me(theirPhone)).isEqualTo(200);

        // The key of the browser in use, as another browser of the same member sees it.
        var second = signedIn("devices-mine");
        var web = others(second).stream().filter(key -> key.startsWith("web-")).findFirst().orElseThrow();
        assertThat(location(submitForm(mine, PAGE, END, Map.of("device", web)))).endsWith("?gone");
        assertThat(home(mine)).isEqualTo(200);
        assertThat(postForm(mine, END, Map.of("_csrf", "made-up", "device", others(mine).getFirst())).statusCode())
                .isNotEqualTo(200);
        assertThat(home(second)).isEqualTo(200);
    }

    @Test
    void thePageDoesNotGiveASessionAway() throws Exception {
        members().member("devices-secret", PASSWORD, "기기비밀");
        var here = signedIn("devices-secret");
        signedIn("devices-secret");
        var page = get(here, PAGE).body();
        var sessions = jdbcTemplate.queryForList("SELECT session_id FROM spring_session WHERE principal_name = ?",
                String.class, "devices-secret");
        assertThat(sessions).hasSize(2);
        assertThat(sessions).noneMatch(page::contains);
    }

    @Test
    void aSessionLeftBehindByAChangedPasswordIsNotListed() throws Exception {
        members().member("devices-changed", PASSWORD, "기기비번");
        var here = signedIn("devices-changed");
        signedIn("devices-changed");
        app("devices-changed");
        assertThat(others(here)).hasSize(2);
        submitForm(here, "/my/profile", "/my/password", Map.of("currentPassword", PASSWORD, "newPassword", "Devices!pass2",
                "newPasswordConfirm", "Devices!pass2"));
        assertThat(others(here)).isEmpty();
        assertThat(get(here, PAGE).body()).contains(">1대<");
    }

    @Test
    void theAppListsAndEndsThemToo() throws Exception {
        members().member("devices-app", PASSWORD, "기기앱");
        var browser = signedIn("devices-app");
        var here = app("devices-app");
        var path = "/api/v1/me/devices";
        assertThat(appCall("GET", path, null, null).statusCode()).as("signed in only").isEqualTo(401);

        var list = appCall("GET", path, here, null).body();
        assertThat((List<Boolean>) JsonPath.read(list, "$[*].current")).containsExactly(true, false);
        assertThat((String) JsonPath.read(list, "$[1].kind")).isEqualTo("COMPUTER");
        String mine = JsonPath.read(list, "$[0].key");
        String web = JsonPath.read(list, "$[1].key");
        assertThat(appCall("DELETE", path + "/" + mine, here, null).statusCode()).as("the app in use").isEqualTo(404);
        assertThat(appCall("DELETE", path + "/" + web, here, null).statusCode()).isEqualTo(204);
        assertThat(home(browser)).isEqualTo(302);
        assertThat(me(here)).isEqualTo(200);
        assertThat(appCall("DELETE", path + "/" + web, here, null).statusCode()).isEqualTo(404);
    }
}
