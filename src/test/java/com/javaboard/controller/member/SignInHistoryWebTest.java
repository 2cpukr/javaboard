package com.javaboard.controller.member;

import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.http.HttpClient;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 로그인 기록: the member's own sign-ins and the failed attempts on their account, nobody else's. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SignInHistoryWebTest extends WebIntegrationTest {

    private static final String PASSWORD = "History!pass1";

    @Autowired
    private UserRepository userRepository;

    private Long registered(String username) throws Exception {
        assertThat(location(submitForm(browser(), "/register", "/register",
                signUpFields(username, PASSWORD, username + "-nick", username + "@example.com"))))
                .isEqualTo("/login?registered");
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    @Test
    void theMembersPagesShowTheLatestSignInAndFailedAttemptsOnTheAccount() throws Exception {
        Long id = registered("history-member");
        registered("history-other");
        assertThat(loginRedirect(browser(), "history-member", "wrong-password")).isEqualTo("/login?error=true");
        assertThat(loginRedirect(browser(), "history-nobody", "wrong-password")).isEqualTo("/login?error=true");
        assertThat(loginRedirect(browser(), "history-other", "wrong-password")).isEqualTo("/login?error=true");

        // A failed attempt names the account it was tried on; an unknown username names none.
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM security_audit_logs "
                + "WHERE action = 'LOGIN_FAILURE' AND user_id = ?", Integer.class, id)).isEqualTo(1);

        var client = browser();
        loginMember(client, "history-member", PASSWORD);
        assertThat(latest(client, "/my")).contains("로그인 기록", "아이디, ", "보기").doesNotContain("실패", "text-rose-700");
        assertThat(get(client, "/my/profile").body()).contains("id=\"my-devices\"").doesNotContain("id=\"failed-sign-in\"");
        // A wrong password with a change of 내 정보 or at 회원 탈퇴 counts too, and shows where the latest one does.
        submitForm(client, "/my/profile", "/my/email", Map.of("email", "history-new@example.com", "currentPassword", "wrong-again"));
        submitForm(client, "/my/withdraw", "/my/withdraw", Map.of("password", "wrong-again"));
        assertThat(latest(client, "/my")).contains("실패, 비밀번호가 틀림", "text-rose-700");

        // Every one is on the full list with how it was tried, newest first.
        var full = get(client, "/my/sign-ins").body();
        assertThat(full).contains("아이디 로그인", "127.0.0.1", "id=\"sign-in-total\">4<");
        assertThat(full.split("본인 확인", -1)).hasSize(3);
        assertThat(full.lastIndexOf("본인 확인")).isLessThan(full.indexOf(">성공<"));

        var other = browser();
        loginMember(other, "history-other", PASSWORD);
        assertThat(get(other, "/my/sign-ins").body().split("class=\"sign-in\"")).hasSize(3);
        jdbcTemplate.update("DELETE FROM security_audit_logs WHERE action = 'LOGIN_FAILURE'");
    }

    /** The line of 마이페이지 that leads to the list. */
    private String latest(HttpClient client, String path) throws Exception {
        var page = get(client, path).body();
        var line = page.substring(page.indexOf("id=\"my-sign-ins-link\""));
        return line.substring(0, line.indexOf("</a>"));
    }

    @Test
    void theFullListShowsEveryRecordOfNinetyDaysAPageAtATimeOnTheWebAndInTheApp() throws Exception {
        Long id = registered("history-many");
        var client = browser();
        loginMember(client, "history-many", PASSWORD);
        jdbcTemplate.update("DELETE FROM security_audit_logs WHERE user_id = ?", id);
        var now = java.time.Instant.now();
        for (int i = 0; i < 25; i++) {
            addSignIn(id, now.minus(java.time.Duration.ofHours(i + 1)), "10.0.0." + i);
        }
        // Older than 90 days: not listed.
        addSignIn(id, now.minus(java.time.Duration.ofDays(91)), "10.9.9.9");

        assertThat(latest(client, "/my")).as("this browser, not the newest record").contains("href=\"/my/sign-ins\"", "아이디, ").doesNotContain("Chrome");
        var first = get(client, "/my/sign-ins").body();
        assertThat(first).contains("로그인 기록", "id=\"sign-in-total\">25<", "10.0.0.0", "10.0.0.19", "href=\"/my/sign-ins?page=2\"")
                .doesNotContain("10.0.0.20", "10.9.9.9");
        assertThat(first.split("class=\"sign-in\"")).hasSize(21);
        var second = get(client, "/my/sign-ins?page=2").body();
        assertThat(second).contains("10.0.0.20", "10.0.0.24").doesNotContain("10.0.0.19<", "10.9.9.9");
        assertThat(second.split("class=\"sign-in\"")).hasSize(6);

        String token = appToken("history-many", PASSWORD);
        var app = send(request("/api/v1/me/sign-ins?page=2").header("Authorization", "Bearer " + token));
        assertThat(app.statusCode()).as(app.body()).isEqualTo(200);
        assertThat((Integer) com.jayway.jsonpath.JsonPath.read(app.body(), "$.total")).isEqualTo(26);
        assertThat((Integer) com.jayway.jsonpath.JsonPath.read(app.body(), "$.page")).isEqualTo(2);
        assertThat((Integer) com.jayway.jsonpath.JsonPath.read(app.body(), "$.totalPages")).isEqualTo(2);
        assertThat((java.util.List<?>) com.jayway.jsonpath.JsonPath.read(app.body(), "$.rows")).hasSize(6);
        assertThat((String) com.jayway.jsonpath.JsonPath.read(app.body(), "$.rows[0].result")).isEqualTo("성공");
        assertThat(send(request("/api/v1/me/sign-ins")).statusCode()).as("signed-in members only").isEqualTo(401);
        assertThat(location(get(browser(), "/my/sign-ins"))).contains("/login");
    }

    private void addSignIn(Long userId, java.time.Instant at, String ip) {
        jdbcTemplate.update("INSERT INTO security_audit_logs (user_id, action, path, success, ip_address, user_agent, detail, "
                + "created_at) VALUES (?, 'LOGIN_SUCCESS', '/login', TRUE, ?, 'Mozilla/5.0 Chrome/140', NULL, ?)",
                userId, ip, java.sql.Timestamp.from(at));
    }

    @Test
    void aMemberWithoutRecordsSeesAnEmptyHistory() throws Exception {
        Long id = registered("history-empty");
        var client = browser();
        loginMember(client, "history-empty", PASSWORD);
        jdbcTemplate.update("DELETE FROM security_audit_logs WHERE user_id = ?", id);
        assertThat(latest(client, "/my")).as("this sign-in needs no record").contains("아이디, ").doesNotContain("실패");
        assertThat(get(client, "/my/sign-ins").body()).contains("sign-in-empty", "기록이 없습니다.");
    }
}
