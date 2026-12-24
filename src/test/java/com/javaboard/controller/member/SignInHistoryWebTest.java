package com.javaboard.controller.member;

import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 로그인 기록 on 마이페이지: the member's own sign-ins and the failed attempts on their account, nobody else's. */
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
    void theMemberPageListsSignInsAndFailedAttemptsOnTheAccount() throws Exception {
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
        // A wrong password at 본인 확인 counts too.
        submitForm(client, "/my/profile/edit", "/my/reauth/password", Map.of("password", "wrong-again", "target", "edit"));

        var page = get(client, "/my/profile").body();
        var history = page.substring(page.indexOf("id=\"sign-in-history\""));
        assertThat(history.split("class=\"sign-in ")).hasSize(4);
        assertThat(history).contains("성공", "실패 · 비밀번호가 틀림", "127.0.0.1");
        // How each was tried is on the full list, newest first.
        var full = get(client, "/my/sign-ins").body();
        assertThat(full).contains("아이디·비밀번호", "본인 확인");
        assertThat(full.indexOf("본인 확인")).isLessThan(full.indexOf(">성공<"));

        var other = browser();
        loginMember(other, "history-other", PASSWORD);
        var otherHistory = get(other, "/my/profile").body();
        assertThat(otherHistory.substring(otherHistory.indexOf("id=\"sign-in-history\"")).split("class=\"sign-in "))
                .hasSize(3);
        jdbcTemplate.update("DELETE FROM security_audit_logs WHERE action = 'LOGIN_FAILURE'");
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

        var home = get(client, "/my/profile").body();
        var box = home.substring(home.indexOf("id=\"sign-in-history\""));
        assertThat(box.split("class=\"sign-in ")).as("the latest three").hasSize(4);
        assertThat(box).contains("id=\"sign-ins-all\"", "href=\"/my/sign-ins\"");

        var first = get(client, "/my/sign-ins").body();
        assertThat(first).contains("로그인 기록", "id=\"sign-in-total\">25<", "10.0.0.0", "10.0.0.19", "href=\"/my/sign-ins?page=2\"")
                .doesNotContain("10.0.0.20", "10.9.9.9");
        assertThat(first.split("class=\"sign-in ")).hasSize(21);
        var second = get(client, "/my/sign-ins?page=2").body();
        assertThat(second).contains("10.0.0.20", "10.0.0.24").doesNotContain("10.0.0.19<", "10.9.9.9");
        assertThat(second.split("class=\"sign-in ")).hasSize(6);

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
        assertThat(get(client, "/my/profile").body()).contains("sign-in-empty", "기록이 없습니다.");
    }
}
