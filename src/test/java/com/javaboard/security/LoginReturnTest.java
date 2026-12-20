package com.javaboard.security;

import com.javaboard.domain.member.User;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URLEncoder;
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
}
