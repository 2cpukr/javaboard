package com.javaboard.security;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An admin screen left alone until its sign-in ran out, or whose browser a member signed in on meanwhile, leads to the
 * admin sign-in page and, once signed in, back to that screen; never to an error page. Usernames start with "aback-".
 */
class AdminSignInReturnTest extends WebIntegrationTest {

    private static final String PASSWORD = "Aback!pass1";
    private static final String SCREEN = "/admin/members?page=1";
    private static final String TO_SIGN_IN = ADMIN_LOGIN + "?next=" + SCREEN;

    private HttpClient signedInAdmin(String username) throws Exception {
        members().admin(username, PASSWORD, AdminRole.SUPER_ADMIN);
        var browser = browser();
        login(browser, username, PASSWORD);
        assertThat(get(browser, SCREEN).statusCode()).isEqualTo(200);
        return browser;
    }

    /** As the browser does it: follows the redirect to the sign-in page and sends its form. */
    private String signInAgain(HttpClient browser, String username) throws Exception {
        var signIn = get(browser, SCREEN).headers().firstValue(HttpHeaders.LOCATION).orElseThrow().replaceFirst("^https?://[^/]+", "");
        return location(submitForm(browser, signIn, ADMIN_LOGIN, Map.of("username", username, "password", PASSWORD)));
    }

    @Test
    void afterTheSessionRanOutTheAdministratorComesBackToTheScreen() throws Exception {
        var browser = signedInAdmin("aback-idle");
        jdbcTemplate.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", "aback-idle");

        assertThat(location(get(browser, "/admin/dashboard"))).as("the screen they land on anyway").isEqualTo(ADMIN_LOGIN);
        assertThat(location(get(browser, SCREEN))).isEqualTo(TO_SIGN_IN);
        assertThat(signInAgain(browser, "aback-idle")).isEqualTo(SCREEN);
        assertThat(get(browser, SCREEN).statusCode()).isEqualTo(200);
    }

    @Test
    void aMemberSignedInOnTheSameBrowserIsAskedForAnAdministratorNotShownAnError() throws Exception {
        var browser = signedInAdmin("aback-taken");
        members().member("aback-member", PASSWORD, "자리바꾼회원");
        loginMember(browser, "aback-member", PASSWORD);

        assertThat(location(get(browser, "/admin/dashboard"))).isEqualTo(ADMIN_LOGIN);
        assertThat(lastAudit("ACCESS_DENIED")).containsEntry("DETAIL", "INSUFFICIENT_PRIVILEGE");
        assertThat(location(get(browser, SCREEN))).isEqualTo(TO_SIGN_IN);
        assertThat(location(postForm(browser, "/admin/logout", Map.of("_csrf", "of-the-old-screen"))))
                .as("the logout button of the screen left open").isEqualTo(ADMIN_LOGIN);
        assertThat(get(browser, "/my/articles").statusCode()).as("the member stays signed in").isEqualTo(200);
        assertThat(signInAgain(browser, "aback-taken")).isEqualTo(SCREEN);
        assertThat(get(browser, SCREEN).statusCode()).isEqualTo(200);
    }

    /** The administrator goes on in the member's session, which "로그인 유지" keeps for weeks; admin rights must not last so. */
    @Test
    void signingInOverAKeptMemberIsAnOrdinaryAdminSession() throws Exception {
        members().admin("aback-kept-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        members().member("aback-kept", PASSWORD, "유지하던회원");
        var browser = browser();
        submitForm(browser, MEMBER_LOGIN, MEMBER_LOGIN,
                Map.of("username", "aback-kept", "password", PASSWORD, KeepSignedIn.PARAMETER, "true"));
        assertThat(idleSeconds("aback-kept")).isGreaterThan(86_400);

        assertThat(signInAgain(browser, "aback-kept-admin")).isEqualTo(SCREEN);
        assertThat(idleSeconds("aback-kept-admin")).isEqualTo(1800);
    }

    private int idleSeconds(String username) {
        return jdbcTemplate.queryForObject("SELECT MAX(MAX_INACTIVE_INTERVAL) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?",
                Integer.class, username);
    }

    @Test
    void savingWhileAMemberIsSignedInOffersToSignInAgain() throws Exception {
        members().member("aback-saving", PASSWORD, "저장하던회원");
        var browser = browser();
        loginMember(browser, "aback-saving", PASSWORD);
        get(browser, "/");

        var path = "/api/admin/members/1/profile";
        var saving = browser.send(request(path).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header("X-XSRF-TOKEN", xsrfToken(browser)).PUT(HttpRequest.BodyPublishers.ofString("{}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(assertProblemAt(saving, 403, path).read("$.signedOut", Boolean.class)).isTrue();
        assertThat(getJson(browser, "/api/admin/settings").body()).as("nothing was being saved").doesNotContain("signedOut");
    }

    @Test
    void onlyAdminScreensAreReturnedTo() throws Exception {
        members().admin("aback-next", PASSWORD, AdminRole.SUPER_ADMIN);
        for (var next : List.of("https://evil.example/admin/", "//evil.example/admin/x", "/admin/logout", "/admin/login?x=1",
                "/admin/../logout", "/boards/free")) {
            var page = ADMIN_LOGIN + "?next=" + java.net.URLEncoder.encode(next, java.nio.charset.StandardCharsets.UTF_8);
            var answer = submitForm(browser(), page, ADMIN_LOGIN, Map.of("username", "aback-next", "password", PASSWORD));
            assertThat(location(answer)).as(next).isEqualTo("/admin/dashboard");
        }
    }
}
