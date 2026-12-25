package com.javaboard.controller.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.member.MemberPurgeService;
import com.javaboard.service.member.UnverifiedMemberCleanup;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.support.WithRecordedMail;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sign-ups never finished are cancelled: with email verification on, a member who still waits to finish the sign-up
 * ({@code signup_pending}) is purged 30 days after joining, nickname included, so others can take it. Members who joined
 * lately, who verified once and then changed the email, who are at level 2 or who have no email stay, and so do members
 * from before verification was on, whatever put them on level 1 later; 마이페이지 tells an unverified member the day. Usernames start with "uvs-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
class UnverifiedSignupTest extends BoardWebTest {

    @Autowired
    private UnverifiedMemberCleanup cleanup;

    @Autowired
    private MemberPurgeService purge;

    @Autowired
    private UserRepository users;

    @Autowired
    private DisplayTime displayTime;

    @BeforeAll
    void seed() {
        setting(EmailVerificationSettings.ENABLED_KEY, "true");
        members(Map.of("uvs-old", "가입만한회원", "uvs-new", "새로온회원", "uvs-changed", "메일바꾼회원",
                "uvs-level2", "레벨둘회원", "uvs-nomail", "메일없는회원"));
        jdbcTemplate.update("UPDATE user_profiles SET email = CONCAT(nickname, '@example.test'), email_verified = false "
                + "WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'uvs-%')");
        jdbcTemplate.update("UPDATE user_profiles SET email = NULL WHERE user_id = (SELECT id FROM users WHERE username = 'uvs-nomail')");
        jdbcTemplate.update("UPDATE user_profiles SET email_verified_at = ? WHERE user_id = (SELECT id FROM users WHERE username = 'uvs-changed')",
                Timestamp.from(Instant.now().minus(Duration.ofDays(90))));
        jdbcTemplate.update("UPDATE users SET member_level = 1, created_at = ? WHERE username LIKE 'uvs-%' AND username <> 'uvs-new'",
                Timestamp.from(Instant.now().minus(Duration.ofDays(31))));
        jdbcTemplate.update("UPDATE users SET member_level = 1, created_at = ? WHERE username = 'uvs-new'",
                Timestamp.from(Instant.now().minus(Duration.ofDays(10))));
        jdbcTemplate.update("UPDATE users SET signup_pending = true WHERE username IN ('uvs-old', 'uvs-new')");
        jdbcTemplate.update("UPDATE users SET member_level = 2 WHERE username = 'uvs-level2'");
    }

    @AfterAll
    void switchOff() {
        setting(EmailVerificationSettings.ENABLED_KEY, "false");
    }

    private void setting(String key, String value) {
        siteSettings().set(key, value);
    }

    private Map<String, Object> state(String nickname) {
        return jdbcTemplate.queryForMap("SELECT u.id, u.username, u.status, u.purged_at, p.nickname FROM users u "
                + "JOIN user_profiles p ON p.user_id = u.id WHERE u.id = (SELECT user_id FROM user_profiles WHERE nickname = ?)",
                nickname);
    }

    /** A member from two years ago, before verification was on: at level 2 with an email nobody ever verified. */
    private Long memberFromBefore(String username, String nickname) {
        members(Map.of(username, nickname));
        var id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
        jdbcTemplate.update("UPDATE user_profiles SET email = ?, email_verified = false WHERE user_id = ?",
                username + "@example.test", id);
        jdbcTemplate.update("UPDATE users SET member_level = 2, created_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(730))), id);
        return id;
    }

    /** What the app is told when it starts: the email still to verify, or null. */
    private Map<String, Object> awaited(String username) throws Exception {
        return JsonPath.read(appCall("GET", "/api/v1/me", appToken(username, PASSWORD), null).body(), "$.emailVerification");
    }

    private void assertKeptAtLevelOne(Long id) {
        assertThat(cleanup.cancelsAt(id)).as("no day is announced").isEmpty();
        purge.cancelUnverified(id, Instant.now());
        assertThat(jdbcTemplate.queryForMap("SELECT member_level, status, purged_at FROM users WHERE id = ?", id))
                .containsEntry("MEMBER_LEVEL", 1).containsEntry("STATUS", "ACTIVE").containsEntry("PURGED_AT", null);
    }

    @Test
    void aMemberFromBeforeVerificationWhoChangesTheEmailIsKept() throws Exception {
        var id = memberFromBefore("uvs-before", "옛날회원");
        var client = confirmedMember("uvs-before");
        submitForm(client, "/my/profile", "/my/email", Map.of("email", "uvs-before2@example.test"));

        assertKeptAtLevelOne(id);
        assertThat(page(client, "/my/profile")).contains("이메일 인증 전입니다.").doesNotContain("signup-cancel-date");
        assertThat(awaited("uvs-before")).containsEntry("email", "uvs-before2@example.test").containsEntry("cancelDate", null);
    }

    @Test
    void aMemberAnAdministratorPutsOnLevelOneIsKept() throws Exception {
        var id = memberFromBefore("uvs-lowered", "내려간회원");
        users.findById(id).ifPresent(user -> {
            user.changeMemberLevel(1);
            users.save(user);
        });
        assertKeptAtLevelOne(id);
        assertThat(awaited("uvs-lowered")).as("verifying would not raise them").isNull();
    }

    @Test
    void signUpsNeverVerifiedAreCancelledAfterThirtyDaysWithTheirNickname() throws Exception {
        var newcomer = member("uvs-new");
        // 30 days after joining (10 days ago), shown as the site's date: computed from the same instant, so the test
        // does not fail when the seed and the check fall on two sides of midnight.
        var cancelsAt = cleanup.cancelsAt(Long.valueOf(userId("uvs-new"))).orElseThrow();
        // About 20 days ahead (the seed writes a plain timestamp, read in the storage time zone, so hours may shift).
        assertThat(Duration.between(Instant.now(), cancelsAt)).isBetween(Duration.ofDays(19), Duration.ofDays(21));
        for (var path : List.of("/my", "/my/profile")) {
            assertThat(page(newcomer, path)).as(path).contains("id=\"signup-cancel-date\"", "까지 인증하지 않으면 가입이 취소됩니다.",
                    displayTime.formatDate(cancelsAt));
        }
        assertThat(page(member("uvs-changed"), "/my/profile")).contains("이메일 인증 전입니다.")
                .doesNotContain("signup-cancel-date");
        // The app shows the same: where the mail went, and the day.
        assertThat(awaited("uvs-new")).containsEntry("email", "새로온회원@example.test")
                .containsEntry("cancelDate", displayTime.formatDate(cancelsAt));
        assertThat(awaited("uvs-level2")).as("writes already").isNull();

        var oldId = state("가입만한회원").get("id");
        assertThat(cleanup.cancelDue()).isEqualTo(1);

        var cancelled = jdbcTemplate.queryForMap("SELECT u.username, u.status, u.purged_at, p.nickname, p.email FROM users u "
                + "JOIN user_profiles p ON p.user_id = u.id WHERE u.id = ?", oldId);
        assertThat(cancelled.get("status")).isEqualTo("WITHDRAWN");
        assertThat(cancelled.get("purged_at")).isNotNull();
        assertThat(cancelled.get("email")).isNull();
        assertThat(cancelled.get("username").toString()).startsWith("삭제된 회원$");
        assertThat(cancelled.get("nickname")).isEqualTo(cancelled.get("username"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_profiles WHERE nickname = '가입만한회원'", Integer.class))
                .as("the nickname is free again").isZero();
        assertThat(String.valueOf(lastAudit("MEMBER_PURGE").get("detail"))).contains("unverified=true");
        for (var kept : new String[]{"새로온회원", "메일바꾼회원", "레벨둘회원", "메일없는회원"}) {
            assertThat(state(kept).get("purged_at")).as(kept).isNull();
        }
        assertThat(cleanup.cancelDue()).as("nothing left").isZero();

        setting(EmailVerificationSettings.ENABLED_KEY, "false");
        try {
            jdbcTemplate.update("UPDATE users SET created_at = ? WHERE username = 'uvs-new'",
                    Timestamp.from(Instant.now().minus(Duration.ofDays(40))));
            assertThat(cleanup.cancelDue()).as("only while verification is on").isZero();
            assertThat(page(newcomer, "/my/profile")).doesNotContain("signup-cancel-date");
        } finally {
            setting(EmailVerificationSettings.ENABLED_KEY, "true");
            jdbcTemplate.update("UPDATE users SET created_at = ? WHERE username = 'uvs-new'",
                    Timestamp.from(Instant.now().minus(Duration.ofDays(10))));
        }
    }
}
