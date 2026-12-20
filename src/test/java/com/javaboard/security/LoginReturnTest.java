package com.javaboard.security;

import com.javaboard.domain.member.User;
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
 * of this site, never another site or the sign-in pages. Usernames start with "back-" (contexts are shared).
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
