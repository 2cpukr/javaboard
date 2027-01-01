package com.javaboard.controller.member;

import com.javaboard.support.AppSocialWebTest;
import com.javaboard.support.FakeSocialServer;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The profile card and 내 정보 say how this browser was signed in, whatever other devices do (user decision 2027-01-01).
 * Usernames and SNS ids start with "way-".
 */
class SignedInWithWebTest extends AppSocialWebTest {

    private static final String PASSWORD = "Member!pass1";
    private static final String INFO = "/my/profile";
    private static final String MARK = "aria-label=\"네이버로 로그인함\"";

    @Test
    void eachBrowserShowsItsOwnSignInWhileAllAreSignedInAtOnce() throws Exception {
        members().member("way-both", PASSWORD, "방법둘다");
        var naver = new FakeSocialServer.User("way-7791", null, "방법7791");
        var byName = browser();
        loginMember(byName, "way-both", PASSWORD);
        PROVIDERS.nextUser("naver", naver);
        submitForm(byName, "/my/profile", "/my/social/naver/link",
                Map.of("edit", "social", "sns", "naver", "currentPassword", PASSWORD));
        assertThat(finishAtProvider(byName, "/oauth2/authorization/naver")).isEqualTo("/my/profile?linked");
        expect(byName, "아이디, ", false); // Went to the SNS to link it, not to sign in.

        var bySns = browser();
        assertThat(signInWith(bySns, "naver", naver)).isEqualTo("/");
        expect(bySns, "네이버, ", true);
        expect(byName, "아이디, ", false);

        // The newest sign-in of the account is now the app's, with the username; then one more with the SNS.
        assertThat(appSignIn("way-both", PASSWORD).statusCode()).isEqualTo(200);
        expect(bySns, "네이버, ", true);
        assertThat(ways(bySns)).as("this browser first, the last used next").containsExactly("네이버", "아이디", "아이디");
        var pkce = Pkce.create();
        var code = query(startInApp(browser(), "naver", naver, pkce)).get("code");
        assertThat(exchange(code, pkce.verifier()).statusCode()).isEqualTo(200);
        assertThat(ways(byName)).containsExactlyInAnyOrder("아이디", "아이디", "네이버", "네이버").startsWith("아이디");

        // A failed attempt after them is told in red, and hides none of them.
        assertThat(appSignIn("way-both", "wrong-password").statusCode()).isEqualTo(401);
        assertThat(get(bySns, "/my/profile").body()).contains("id=\"failed-sign-in\"", "로그인 실패, 비밀번호가 틀림");
        assertThat(ways(bySns)).hasSize(4);

        // Signed in with the username in the same browser later, it says so.
        submitForm(bySns, "/my", "/logout", Map.of());
        loginMember(bySns, "way-both", PASSWORD);
        expect(bySns, "아이디, ", false);
    }

    /** Another device is signed out from 내 정보, which stays; this one has no button. */
    @Test
    void anotherDeviceIsSignedOutFromMyInfo() throws Exception {
        members().member("way-end", PASSWORD, "방법끊기");
        var here = browser();
        loginMember(here, "way-end", PASSWORD);
        assertThat(get(here, INFO).body()).contains("지금 이 기기").doesNotContain("name=\"device\"");
        var other = browser();
        loginMember(other, "way-end", PASSWORD);
        var key = Pattern.compile("name=\"device\" value=\"([^\"]+)\"").matcher(get(here, INFO).body());
        assertThat(key.find()).isTrue();
        var answer = submitForm(here, INFO, "/my/sign-ins/end", Map.of("device", key.group(1), "from", "info"));
        assertThat(location(answer)).endsWith("/my/profile?signedOut");
        assertThat(get(here, location(answer)).body()).contains("로그아웃했습니다.").doesNotContain("name=\"device\"");
        assertThat(get(other, INFO).statusCode()).isEqualTo(302);

        loginMember(other, "way-end", PASSWORD);
        assertThat(location(submitForm(here, INFO, "/my/sign-ins/end-others", Map.of("from", "info")))).endsWith("/my/profile?othersSignedOut");
        assertThat(get(other, INFO).statusCode()).isEqualTo(302);
        assertThat(get(here, INFO).body()).doesNotContain("id=\"end-other-sign-ins\"");
    }

    /** How each device of the box 로그인한 기기 was signed in, in its order. */
    private List<String> ways(HttpClient browser) throws Exception {
        return Pattern.compile("class=\"my-device-way\">.*?</span>\\s*<span>([^<]+)</span>", Pattern.DOTALL)
                .matcher(get(browser, INFO).body()).results().map(found -> found.group(1)).toList();
    }

    /** The line of 마이페이지, the first device of 내 정보 and the mark on the profile card. */
    private void expect(HttpClient browser, String way, boolean mark) throws Exception {
        var page = get(browser, "/my").body();
        var line = page.substring(page.indexOf("id=\"my-sign-ins-link\""));
        assertThat(line.substring(0, line.indexOf("</a>"))).contains(way);
        assertThat(way).startsWith(ways(browser).getFirst());
        assertThat(page.contains(MARK)).as("the mark of the SNS on the card").isEqualTo(mark);
    }
}
