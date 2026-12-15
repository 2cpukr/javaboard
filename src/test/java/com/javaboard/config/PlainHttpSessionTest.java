package com.javaboard.config;

import com.javaboard.controller.board.BoardWebTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Without the {@code prod} profile (development and test servers, often without a certificate) members sign in over
 * plain HTTP: the session cookie is not Secure, so the browser sends it back on http:// addresses. {@link
 * ProdProfileTest} checks that production marks it Secure.
 */
class PlainHttpSessionTest extends BoardWebTest {

    @Test
    void membersStaySignedInOverPlainHttpWithoutTheProdProfile() throws Exception {
        members(Map.of("http-member", "HTTP회원"));
        var client = browser();
        var signedIn = submitLogin(client, "http-member", PASSWORD);
        assertThat(signedIn.statusCode()).isEqualTo(302);
        assertThat(signedIn.headers().allValues(HttpHeaders.SET_COOKIE))
                .filteredOn(cookie -> cookie.startsWith("SESSION="))
                .singleElement()
                .satisfies(cookie -> assertThat(cookie).contains("HttpOnly", "SameSite=Lax").doesNotContain("Secure"));
        var profile = get(client, "/my/profile");
        assertThat(profile.statusCode()).as("the session works on http://").isEqualTo(200);
        assertThat(profile.body()).contains("HTTP회원");
    }
}
