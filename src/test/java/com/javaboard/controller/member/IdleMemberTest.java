package com.javaboard.controller.member;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.member.MemberPurgeService;
import com.javaboard.service.member.idle.IdleMemberCleanup;
import com.javaboard.service.member.idle.IdleMemberKeeper;
import com.javaboard.support.RecordingMail;
import com.javaboard.support.WithRecordedMail;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Members who stopped coming: told once by mail 30 days ahead and then purged, one year after the last visit without a
 * post or comment and three years with one. A visit in between keeps them, and so do a block, the administrator's part
 * and a module that says so; a mail that cannot go out does not. Usernames start with "idl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithRecordedMail
@Import(IdleMemberTest.Keeping.class)
class IdleMemberTest extends BoardWebTest {

    /** Ids a made-up module keeps. */
    private static final Set<Long> KEPT = ConcurrentHashMap.newKeySet();

    @TestConfiguration
    static class Keeping {
        @Bean
        IdleMemberKeeper keepsSome() {
            return (Collection<Long> ids, Instant before) -> ids.stream().filter(KEPT::contains).collect(Collectors.toSet());
        }
    }

    @Autowired
    private IdleMemberCleanup cleanup;

    @Autowired
    private MemberPurgeService purges;

    private long post;

    @BeforeAll
    void seed() throws Exception {
        var board = board(openGroup("idl_group", "정리 그룹"), "idl_board", "정리 게시판", true);
        members(Map.of("idl-writer", "오래된글쓴이"));
        post = write(member("idl-writer"), board, "오래된 글", "남아야 하는 글");
    }

    @AfterEach
    void putBack() {
        KEPT.clear();
        RecordingMail.clear();
        siteSettings().set(IdleMemberCleanup.SILENT_KEY, "12");
        siteSettings().set(IdleMemberCleanup.DAILY_KEY, "50");
        siteSettings().set(MailSettings.HOST_KEY, "localhost");
        jdbcTemplate.update("UPDATE users SET last_login_at = ?, idle_noticed_at = NULL WHERE username LIKE 'idl-%'", at(0));
    }

    @AfterAll
    void forgetMails() {
        RecordingMail.clear();
    }

    private static Timestamp at(long daysAgo) {
        return Timestamp.from(Instant.now().minus(Duration.ofDays(daysAgo)));
    }

    /** A member who joined and was last here so many days ago. */
    private Long gone(String username, String nickname, long days) {
        members(Map.of(username, nickname));
        return gone(username, days);
    }

    private Long gone(String username, long days) {
        var id = Long.valueOf(userId(username));
        jdbcTemplate.update("UPDATE user_profiles SET email = ? WHERE user_id = ?", username + "@example.test", id);
        jdbcTemplate.update("UPDATE users SET created_at = ?, last_login_at = ? WHERE id = ?", at(days + 1), at(days), id);
        return id;
    }

    private void toldDaysAgo(Long id, long days) {
        jdbcTemplate.update("UPDATE users SET idle_noticed_at = ? WHERE id = ?", at(days), id);
    }

    private boolean purged(Long id) {
        return jdbcTemplate.queryForObject("SELECT purged_at FROM users WHERE id = ?", Timestamp.class, id) != null;
    }

    private boolean told(Long id) {
        return jdbcTemplate.queryForObject("SELECT idle_noticed_at FROM users WHERE id = ?", Timestamp.class, id) != null;
    }

    private static List<String> mailed() {
        return RecordingMail.SENT.stream().map(mail -> mail.getTo()[0]).filter(to -> to.startsWith("idl-")).toList();
    }

    @Test
    void aSilentMemberIsToldOnceAndPurgedThirtyDaysLater() {
        var id = gone("idl-silent", "조용한회원", 400);
        var lately = gone("idl-lately", "가끔온회원", 300);
        cleanup.run();
        cleanup.run();
        assertThat(mailed()).as("one mail, and none for who came within the year").containsExactly("idl-silent@example.test");
        assertThat(RecordingMail.to("idl-silent@example.test").getText())
                .contains("https://board.example.test/login", "회원 정보를 삭제합니다").doesNotContain("{");
        assertThat(jdbcTemplate.queryForObject("SELECT result FROM mail_request_logs WHERE kind = 'IDLE_NOTICE' AND user_id = ?",
                String.class, id)).isEqualTo("SENT");
        assertThat(purged(id)).as("long past the year, but only just told").isFalse();

        toldDaysAgo(id, 28);
        cleanup.run();
        assertThat(purged(id)).as("the thirty days are not over").isFalse();

        toldDaysAgo(id, 32);
        cleanup.run();
        assertThat(purged(id)).isTrue();
        assertThat(told(id)).as("the notice goes with the rest").isFalse();
        assertThat(purged(lately)).isFalse();
        var row = jdbcTemplate.queryForMap("SELECT u.username, p.nickname, p.email FROM users u JOIN user_profiles p ON p.user_id = u.id WHERE u.id = ?", id);
        assertThat(row.get("email")).isNull();
        assertThat(row.get("nickname")).as("free for others").isEqualTo(row.get("username"));
        assertThat(String.valueOf(lastAudit("MEMBER_PURGE").get("detail"))).contains("idle=true");
        members(Map.of("idl-silent", "조용한회원")); // Both names can be taken again at once.
    }

    @Test
    void aMemberWhoWroteHasThreeYearsAndThePostKeepsTheNickname() throws Exception {
        var id = gone("idl-writer", 400);
        cleanup.run();
        assertThat(told(id)).as("a year is for who never wrote").isFalse();

        jdbcTemplate.update("UPDATE users SET points = 1250 WHERE id = ?", id);
        gone("idl-writer", 1100);
        cleanup.run();
        assertThat(RecordingMail.to("idl-writer@example.test").getText())
                .contains("닉네임과 함께 그대로 남고", "남은 포인트 1,250점은 사라집니다.").doesNotContain("{");

        toldDaysAgo(id, 32);
        cleanup.run();
        assertThat(purged(id)).isTrue();
        assertThat(get(browser(), "/boards/idl_board/" + post).body()).contains("남아야 하는 글", "오래된글쓴이");
    }

    @Test
    void comingBackStartsItAllOver() throws Exception {
        var id = gone("idl-back", "돌아온회원", 400);
        toldDaysAgo(id, 32);
        member("idl-back");
        cleanup.run();
        assertThat(purged(id)).isFalse();
        assertThat(purges.purgeIdle(id, Instant.now().plusSeconds(60), Instant.now(), true)).as("also one who comes at that moment").isFalse();

        // Gone again for over a year: the old notice does not count.
        jdbcTemplate.update("UPDATE users SET created_at = ?, last_login_at = ?, idle_noticed_at = ? WHERE id = ?", at(900), at(400), at(401), id);
        cleanup.run();
        assertThat(purged(id)).isFalse();
        assertThat(mailed()).containsExactly("idl-back@example.test");
    }

    @Test
    void aMailThatCannotGoOutDoesNotKeepTheMember() {
        var noEmail = gone("idl-noemail", "메일없이온회원", 400);
        jdbcTemplate.update("UPDATE user_profiles SET email = NULL WHERE user_id = ?", noEmail);
        var failing = gone("idl-failing", "메일막힌회원", 400);
        siteSettings().set(MailSettings.HOST_KEY, "");
        cleanup.run();
        assertThat(mailed()).isEmpty();
        assertThat(told(noEmail)).as("the wait has begun").isTrue();
        assertThat(told(failing)).isTrue();
        assertThat(purged(noEmail)).isFalse();

        toldDaysAgo(noEmail, 32);
        toldDaysAgo(failing, 32);
        cleanup.run();
        assertThat(purged(noEmail)).isTrue();
        assertThat(purged(failing)).isTrue();
    }

    @Test
    void blockedMembersAndThoseAModuleKeepsStay() {
        var blocked = gone("idl-blocked", "막힌회원", 2000);
        jdbcTemplate.update("UPDATE users SET status = 'BLOCKED' WHERE id = ?", blocked);
        var kept = gone("idl-kept", "남겨둘회원", 2000);
        KEPT.add(kept);
        toldDaysAgo(blocked, 32);
        toldDaysAgo(kept, 32);
        cleanup.run();
        assertThat(purged(blocked)).isFalse();
        assertThat(purged(kept)).isFalse();
    }

    @Test
    void zeroTurnsItOffAndTheDailyMailsAreCounted() {
        var first = gone("idl-many1", "많은회원하나", 400);
        var second = gone("idl-many2", "많은회원둘", 400);
        siteSettings().set(IdleMemberCleanup.SILENT_KEY, "0");
        cleanup.run();
        assertThat(told(first) || told(second)).isFalse();

        siteSettings().set(IdleMemberCleanup.SILENT_KEY, "12");
        siteSettings().set(IdleMemberCleanup.DAILY_KEY, "1");
        cleanup.run();
        assertThat(mailed()).containsExactly("idl-many1@example.test");
        assertThat(told(second)).as("tomorrow").isFalse();
        cleanup.run();
        assertThat(mailed()).containsExactly("idl-many1@example.test", "idl-many2@example.test");
    }
}
