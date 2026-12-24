package com.javaboard.security;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A sign-in form sent once more after it signed its browser in (the button pressed twice, the page open in two tabs)
 * leads on to the page the member came from or the home page, not to an error page; what else fails the CSRF check is
 * refused as before. Usernames start with "again-".
 */
class SignedInAlreadyTest extends WebIntegrationTest {

    private static final String PASSWORD = "Again!pass1";

    private Map<String, Object> form(HttpClient client, String loginPage, String username) throws Exception {
        return filledIn(client, loginPage, Map.of("username", username, "password", PASSWORD));
    }

    private void sentAgain(String loginPage, String username, String home, String ownPage) throws Exception {
        var client = browser();
        var form = form(client, loginPage, username);
        assertThat(location(postForm(client, loginPage, form))).isEqualTo(home);
        assertThat(location(postForm(client, loginPage, form))).as("the same form once more").isEqualTo(home);
        assertThat(get(client, ownPage).statusCode()).as("still signed in").isEqualTo(200);
    }

    @Test
    void theSameFormSentAgainGoesToTheHomePage() throws Exception {
        members().member("again-member", PASSWORD, "다시회원");
        members().admin("again-admin", PASSWORD, AdminRole.SUPER_ADMIN);

        sentAgain(MEMBER_LOGIN, "again-member", "/", "/my/articles");
        sentAgain(ADMIN_LOGIN, "again-admin", "/admin/dashboard", "/admin/dashboard");
    }

    /** The sign-in page left open in one tab, used after signing in in another: on to the page it was opened from. */
    @Test
    void aFormLeftOpenGoesOnToThePageItWasOpenedFrom() throws Exception {
        members().member("again-tabs", PASSWORD, "다시두탭");
        var client = browser();
        var page = MEMBER_LOGIN + "?next=%2Fboards%2Ffree%2F12";
        var form = form(client, page, "again-tabs");
        submitLogin(client, "again-tabs", PASSWORD);

        var left = postForm(client, MEMBER_LOGIN, form, page);
        assertThat(left.headers().firstValue(HttpHeaders.LOCATION).orElseThrow()).endsWith(page);
        assertThat(location(get(client, page))).isEqualTo("/boards/free/12");
    }

    @Test
    void anotherAccountAnotherFormAndAVisitorAreStillRefused() throws Exception {
        members().member("again-first", PASSWORD, "다시첫째");
        members().member("again-second", PASSWORD, "다시둘째");
        var client = browser();
        var second = form(client, MEMBER_LOGIN, "again-second");
        loginMember(client, "again-first", PASSWORD);

        assertThat(postForm(client, MEMBER_LOGIN, second).statusCode())
                .as("nobody goes on as the account that is signed in while typing another").isEqualTo(403);
        assertThat(postForm(client, "/logout", Map.of("username", "again-first", "_csrf", second.get("_csrf"))).statusCode())
                .as("not a sign-in form").isEqualTo(403);
        assertThat(get(client, "/my/articles").statusCode()).as("and stays signed in").isEqualTo(200);

        var visitor = Map.of("username", "again-first", "password", PASSWORD, "_csrf", "wrong");
        assertThat(postForm(browser(), ADMIN_LOGIN, visitor).statusCode()).isEqualTo(403);
        assertThat(location(postForm(browser(), MEMBER_LOGIN, visitor))).isEqualTo("/login?expired");
    }
}
