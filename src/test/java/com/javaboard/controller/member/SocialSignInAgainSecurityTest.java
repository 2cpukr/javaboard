package com.javaboard.controller.member;

import com.javaboard.support.AppSocialWebTest;
import com.javaboard.support.FakeSocialServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Linking an SNS account and confirming who the member is ask for the sign-in at the SNS again, so that an account
 * which merely happens to be signed in in the browser does not count (user decision 2027-01-01); the buttons of the login page do
 * not. Usernames and SNS ids start with "again-".
 */
class SocialSignInAgainSecurityTest extends AppSocialWebTest {

    private static final String PASSWORD = "Member!pass1";
    private static final String[] ASKING = {"auth_type", "prompt"};

    @ParameterizedTest
    @CsvSource({"naver, auth_type, reauthenticate", "kakao, prompt, login", "google, prompt, select_account"})
    void linkingAsksForTheSignInAtTheSnsAgain(String provider, String name, String value) throws Exception {
        appSignUp("again-" + provider, PASSWORD, "다시" + provider, "again-" + provider + "@example.com");
        var browser = browser();
        loginMember(browser, "again-" + provider, PASSWORD);
        PROVIDERS.nextUser(provider, person(provider, "7781"));
        submitForm(browser, "/my/profile", "/my/social/" + provider + "/link",
                Map.of("edit", "social", "sns", provider, "currentPassword", PASSWORD));
        assertThat(finishAtProvider(browser, "/oauth2/authorization/" + provider)).isEqualTo("/my/profile?linked");
        assertThat(PROVIDERS.lastAuthorization(provider)).containsEntry(name, value).containsKeys("state", "code_challenge");

        assertThat(signInWith(browser(), provider, person(provider, "7781"))).isEqualTo("/");
        assertThat(PROVIDERS.lastAuthorization(provider)).as("the login page's button").doesNotContainKeys(ASKING);
    }

    @Test
    void confirmingWhoTheMemberIsAsksToo() throws Exception {
        var browser = browser();
        var naver = person("naver", "7782");
        assertThat(signInWith(browser, "naver", naver)).isEqualTo("/register/social");
        submitForm(browser, "/register/social", "/register/social", socialSignUp("다시확인", "again-confirm@example.com"));
        PROVIDERS.nextUser("naver", naver);
        submitForm(browser, "/my/profile?edit=social", "/my/reauth/sns/naver", Map.of("target", "social"));
        assertThat(finishAtProvider(browser, "/oauth2/authorization/naver")).isEqualTo("/my/profile?edit=social");
        assertThat(PROVIDERS.lastAuthorization("naver")).containsEntry("auth_type", "reauthenticate");
    }

    @Test
    void theAppAsksForItOnlyToConfirm() throws Exception {
        var browser = browser();
        var start = "/app/social/naver?challenge=" + Pkce.create().challenge();
        PROVIDERS.nextUser("naver", person("naver", "7783"));
        finishAtProvider(browser, location(get(browser, start + "&again=true")));
        assertThat(PROVIDERS.lastAuthorization("naver")).containsEntry("auth_type", "reauthenticate");

        PROVIDERS.nextUser("naver", person("naver", "7783"));
        finishAtProvider(browser, location(get(browser, start)));
        assertThat(PROVIDERS.lastAuthorization("naver")).as("signing in next in the same browser").doesNotContainKeys(ASKING);
    }

    private static FakeSocialServer.User person(String provider, String id) {
        return new FakeSocialServer.User(provider.equals("kakao") ? id : "again-" + id, null, "다시" + id);
    }
}
