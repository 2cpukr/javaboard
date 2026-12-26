package com.javaboard.controller.admin.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.security.LoginAttemptLimiter;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The member list says why a member cannot sign in (wrong passwords, an email not verified) and an administrator lets
 * them in again, by "풀기" or by saving a new password; a member an administrator blocked stays blocked. Usernames start
 * with "lockm-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberSignInLockTest extends BoardWebTest {

    private static final String ADMIN = "lockm-admin";
    /** The members' addresses; the tests' own (127.0.0.1) stays out of it. */
    private static final String ADDRESS = "203.0.113.77";

    @Autowired
    private LoginAttemptLimiter limiter;

    @BeforeAll
    void seed() {
        siteSettings().set("login.max_failures_per_account_ip", "3");
        menuAdmin(ADMIN, PASSWORD);
        members(Map.of("lockm-typo", "막힘오타", "lockm-many", "막힘여럿", "lockm-reset", "막힘새비번", "lockm-blocked", "막힘차단",
                "lockm-email", "막힘인증"));
    }

    /** Wrong passwords for the username until its lock at the address begins. */
    private void lock(String username, String address) {
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure(username, address);
        }
        assertThat(limiter.isLocked(username, address)).isTrue();
    }

    private void lockAccount(String username) {
        var member = userRepository.findByUsername(username).orElseThrow();
        member.setLockedUntil(Instant.now().plus(Duration.ofMinutes(20)));
        userRepository.save(member);
    }

    private String list(String username) throws Exception {
        var admin = browser();
        login(admin, ADMIN, PASSWORD);
        return page(admin, "/admin/members?q=" + username);
    }

    private int unlock(String username) throws Exception {
        return sendJson("DELETE", "/api/admin/members/" + userId(username) + "/sign-in-lock", ADMIN, PASSWORD, "").statusCode();
    }

    @Test
    void aMemberKeptOutByWrongPasswordsIsShownAndLetInAgain() throws Exception {
        assertThat(list("lockm-typo")).doesNotContain("로그인 막힘 ~", "이메일 인증 전");
        lock("lockm-typo", ADDRESS);
        assertThat(list("lockm-typo")).contains("로그인 막힘 ~", "class=\"unlock-sign-in ");

        assertThat(unlock("lockm-typo")).isEqualTo(204);
        assertThat(limiter.isLocked("lockm-typo", ADDRESS)).isFalse();
        assertThat(list("lockm-typo")).doesNotContain("로그인 막힘 ~");
        assertThat(jdbcTemplate.queryForList("SELECT detail FROM admin_audit_logs WHERE action = 'MEMBER_SIGN_IN_UNLOCK' "
                + "AND target_id = ?", String.class, userId("lockm-typo"))).containsExactly("username=" + ADMIN);
    }

    @Test
    void theAccountsOwnLockIsShownAndLiftedToo() throws Exception {
        lockAccount("lockm-many");
        assertThat(list("lockm-many")).contains("로그인 막힘 ~");
        assertThat(unlock("lockm-many")).isEqualTo(204);
        assertThat(userRepository.findByUsername("lockm-many").orElseThrow().getLockedUntil()).isNull();
        assertThat(list("lockm-many")).doesNotContain("로그인 막힘 ~");
    }

    @Test
    void aNewPasswordLetsTheMemberInAtOnceButOtherChangesDoNot() throws Exception {
        lock("lockm-reset", ADDRESS);
        lockAccount("lockm-reset");
        var path = "/api/admin/members/" + userId("lockm-reset");
        var renamed = sendJson("PUT", path, ADMIN, PASSWORD, """
                {"nickname":"막힘새이름","email":"lockm-reset2@example.com","password":""}
                """);
        assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
        assertThat(JsonPath.parse(renamed.body()).read("$.signInLockedUntil", String.class)).isNotNull();
        assertThat(limiter.isLocked("lockm-reset", ADDRESS)).isTrue();

        var saved = sendJson("PUT", path, ADMIN, PASSWORD, """
                {"nickname":"막힘새이름","email":"lockm-reset2@example.com","password":"N3w!password"}
                """);
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.parse(saved.body()).read("$.signInLockedUntil", String.class)).isNull();
        assertThat(limiter.isLocked("lockm-reset", ADDRESS)).isFalse();
        assertThat(userRepository.findByUsername("lockm-reset").orElseThrow().getLockedUntil()).isNull();
    }

    @Test
    void aBlockedMemberStaysBlocked() throws Exception {
        lock("lockm-blocked", ADDRESS);
        assertThat(sendJson("PATCH", "/api/admin/members/" + userId("lockm-blocked") + "/status", ADMIN, PASSWORD,
                "{\"status\":\"BLOCKED\",\"reason\":\"광고\",\"noEnd\":true}").statusCode()).isEqualTo(200);
        assertThat(list("lockm-blocked")).contains(">차단 해제<").doesNotContain("로그인 막힘 ~");
        assertThat(unlock("lockm-blocked")).isEqualTo(204);
        assertThat(userRepository.findByUsername("lockm-blocked").orElseThrow().getStatus()).isEqualTo(MemberStatus.BLOCKED);
    }

    @Test
    void aMemberWhoHasNotVerifiedTheirEmailIsMarked() throws Exception {
        var member = userRepository.findByUsername("lockm-email").orElseThrow();
        member.awaitSignupVerification(1);
        userRepository.save(member);
        assertThat(list("lockm-email")).contains(">이메일 인증 전</span>");
    }

    @Test
    void onlyAnAdministratorMayLetAMemberIn() throws Exception {
        assertThat(sendJson("DELETE", "/api/admin/members/" + userId("lockm-typo") + "/sign-in-lock", "lockm-many", PASSWORD, "")
                .statusCode()).isEqualTo(403);
        assertThat(sendJson("DELETE", "/api/admin/members/999999999/sign-in-lock", ADMIN, PASSWORD, "").statusCode()).isEqualTo(404);
    }
}
