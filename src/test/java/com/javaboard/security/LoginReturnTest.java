package com.javaboard.security;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Signing in from a page (the login links add {@code ?next=}, site-ui/common.js) comes back to that page; only a page
 * of this site, never another site or the sign-in pages. Signing out stays on the page, when visitors may open it.
 * Usernames start with "back-" (contexts are shared).
 */
class LoginReturnTest extends WebIntegrationTest {

    private static final String PASSWORD = "Back!pass1";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String signInFrom(String username, String next) throws Exception {
        var client = browser();
        var loginPage = "/login?next=" + URLEncoder.encode(next, StandardCharsets.UTF_8);
        return location(submitLogin(client, loginPage, username, PASSWORD));
    }

    @Test
    void membersComeBackToThePageTheyWereReading() throws Exception {
        userRepository.save(new User("back-reader", passwordEncoder.encode(PASSWORD)));
        assertThat(signInFrom("back-reader", "/boards/free/12?page=2")).isEqualTo("/boards/free/12?page=2");
        assertThat(signInFrom("back-reader", "/boards/free/12?cpage=2#comment-write")).as("and to the place on it")
                .isEqualTo("/boards/free/12?cpage=2#comment-write");
        assertThat(signInFrom("back-reader", "https://evil.example/boards")).isEqualTo("/");
        assertThat(signInFrom("back-reader", "//evil.example/boards")).isEqualTo("/");
        assertThat(signInFrom("back-reader", "/\\evil.example")).isEqualTo("/");
        assertThat(signInFrom("back-reader", "/register")).isEqualTo("/");
        assertThat(signInFrom("back-reader", "/login?error=true")).isEqualTo("/");
        assertThat(loginRedirect(browser(), "back-reader", PASSWORD)).isEqualTo("/");
    }

    @Test
    void visitorsSentToTheLoginPageComeBackToWhatTheyAsked() throws Exception {
        userRepository.save(new User("back-writer", passwordEncoder.encode(PASSWORD)));
        var client = browser();
        var login = location(get(client, "/my/articles?board=3"));
        assertThat(login).isEqualTo("/login?next=/my/articles?board=3");
        var rawLogin = get(client, "/my/articles?board=3").headers().firstValue(HttpHeaders.LOCATION).orElseThrow();
        assertThat(rawLogin).endsWith("/login?next=%2Fmy%2Farticles%3Fboard%3D3");
        assertThat(location(submitLogin(client, rawLogin.substring(rawLogin.indexOf("/login")), "back-writer", PASSWORD)))
                .isEqualTo("/my/articles?board=3");
    }

    @Test
    void aButtonThatNeedsASignInComesBackToThePageItWasOn() throws Exception {
        var client = browser();
        get(client, "/login");
        var page = "http://localhost:" + port + "/boards/free/12?page=2";
        assertThat(location(post(client, "/boards/free/12/scrap", page))).isEqualTo("/login?next=/boards/free/12?page=2");
        assertThat(location(post(client, "/boards/free/12/scrap", "https://evil.example/boards/free/12"))).isEqualTo("/login");
        assertThat(location(post(client, "/boards/free/12/scrap", null))).isEqualTo("/login");
    }

    @Test
    void aWrongPasswordKeepsThePageToComeBackTo() throws Exception {
        members().member("back-typo", PASSWORD, "돌아온오타");
        var client = browser();
        var refused = submitLogin(client, "/login?next=%2Fboards%2Ffree%3Fpage%3D2", "back-typo", "Wrong!pass1");
        var address = refused.headers().firstValue(HttpHeaders.LOCATION).orElseThrow();
        assertThat(address).as("so the browser's Back leads there too").endsWith("/login?error=true&next=%2Fboards%2Ffree%3Fpage%3D2");
        assertThat(location(submitLogin(client, address.substring(address.indexOf("/login")), "back-typo", PASSWORD)))
                .isEqualTo("/boards/free?page=2");
    }

    /** Signed in in another tab, or gone back in the browser. */
    @Test
    void aMemberSignedInAlreadyIsNotAskedAgain() throws Exception {
        members().member("back-already", PASSWORD, "이미들어온");
        members().admin("back-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        var member = browser();
        loginMember(member, "back-already", PASSWORD);
        assertThat(location(get(member, "/login?next=%2Fboards%2Ffree%2F12%3Fpage%3D2"))).isEqualTo("/boards/free/12?page=2");
        assertThat(location(get(member, "/login?error=true&next=%2Fmy"))).isEqualTo("/my");
        for (var elsewhere : new String[]{"", "?next=", "?next=%2F%2Fevil.example", "?next=https%3A%2F%2Fevil.example",
                "?next=%2Flogin", "?next=%2Flogout"}) {
            assertThat(location(get(member, "/login" + elsewhere))).as(elsewhere).isEqualTo("/");
        }
        // An administrator has no member sign-in in this browser yet: the form.
        var admin = browser();
        login(admin, "back-admin", PASSWORD);
        assertThat(get(admin, "/login").body()).contains("id=\"username\"");
    }

    @Test
    void signingOutStaysOnThePageVisitorsMayOpen() throws Exception {
        members().member("back-leaver", PASSWORD, "나가는회원");
        var site = "http://localhost:" + port;
        assertThat(signOutFrom(site + "/boards/free/12?page=2")).isEqualTo("/boards/free/12?page=2");
        assertThat(signOutFrom(site + "/")).isEqualTo("/");
        for (var closed : new String[]{site + "/my", site + "/my/articles?page=2", site + "/messages", site + "/notifications",
                site + "/boards/free/write", site + "/admin/dashboard", "https://evil.example/boards/free/12", null}) {
            assertThat(signOutFrom(closed)).as(closed).isEqualTo("/");
        }
    }

    /** Where 로그아웃 on this page leads. */
    private String signOutFrom(String page) throws Exception {
        var client = browser();
        loginMember(client, "back-leaver", PASSWORD);
        get(client, "/");
        var left = location(post(client, "/logout", page));
        assertThat(get(client, "/").body()).as("signed out").contains("id=\"login-card\"");
        return left;
    }

    private HttpResponse<String> post(HttpClient client, String path, String referer) throws Exception {
        var request = htmlRequest(path).header("X-XSRF-TOKEN", xsrfToken(client))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                .POST(HttpRequest.BodyPublishers.noBody());
        if (referer != null) {
            request.header(HttpHeaders.REFERER, referer);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
