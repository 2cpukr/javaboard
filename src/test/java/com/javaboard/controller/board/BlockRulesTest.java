package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.message.BlockLimits;
import com.javaboard.service.message.BlockRules;
import com.javaboard.service.point.PointSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who may block (차단하기, site settings block.*, off by default in tests): days since joining, a level, points when
 * points are on, so many blocks in so many days, and so many members at once. The member menu offers "차단하기" only
 * to those who may, never on an administrator's name; 차단 관리 lists the rules and hides the form; the server refuses
 * the same; the app asks first. Usernames start with "brl-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BlockRulesTest extends BoardWebTest {

    @Autowired
    private AdminUserRepository adminUserRepository;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("brl-blocker", "규칙막는이", "brl-a", "규칙가", "brl-b", "규칙나", "brl-c", "규칙다",
                "brl-admin", "규칙관리자"));
        adminUserRepository.save(new AdminUser(userRepository.findByUsername("brl-admin").orElseThrow(), AdminRole.ADMIN));
        var group = openGroup("brl_group", "차단 규칙 그룹");
        board = board(group, "brl_free", "차단 규칙 자유", true);
    }

    @AfterEach
    void rulesOff() {
        siteSettings().restore();
        jdbcTemplate.update("DELETE FROM message_blocks WHERE blocker_id IN (SELECT id FROM users WHERE username LIKE 'brl-%')");
        jdbcTemplate.update("DELETE FROM member_audit_logs WHERE action = 'MESSAGE_BLOCK' "
                + "AND user_id IN (SELECT id FROM users WHERE username LIKE 'brl-%')");
        jdbcTemplate.update("UPDATE users SET created_at = ?, member_level = 2, points = 0 WHERE username = 'brl-blocker'",
                Timestamp.from(Instant.now()));
    }

    private String key(String username) {
        return jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = ?", String.class, username);
    }

    private int block(String nickname) throws Exception {
        return submitForm(member("brl-blocker"), "/my/blocks", "/my/blocks", Map.of("nickname", nickname)).statusCode();
    }

    private void joinedDaysAgo(int days) {
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE username = 'brl-blocker'",
                Timestamp.from(Instant.now().minusSeconds(days * 24L * 3600)));
    }

    @Test
    void newMembersAndLowLevelsGetNoBlockMenuAndAreRefused() throws Exception {
        long id = write(member("brl-a"), board, "가의 글", "본문");
        var path = "/boards/brl_free/" + id;
        var menu = "data-member-block=\"/members/" + key("brl-a") + "/block\"";
        assertThat(page(member("brl-blocker"), path)).as("rules off").contains(menu);

        siteSettings().set(BlockRules.MEMBER_DAYS_KEY, 90);
        assertThat(page(member("brl-blocker"), path)).as("joined just now").doesNotContain(menu);
        var blocks = page(member("brl-blocker"), "/my/blocks");
        assertThat(blocks).contains("차단 조건", "가입한 지 90일이 지난 회원", "레벨 2 이상", "관리자는 차단할 수 없음",
                "지금은 차단 조건을 채우지 못해").doesNotContain("name=\"nickname\"");
        assertThat(block("규칙가")).isEqualTo(200);
        assertThat(page(member("brl-blocker"), "/my/blocks")).contains("차단한 회원이 없습니다.");

        joinedDaysAgo(91);
        siteSettings().set(BlockRules.MIN_LEVEL_KEY, 3);
        assertThat(page(member("brl-blocker"), path)).as("level 2 of 3").doesNotContain(menu);
        jdbcTemplate.update("UPDATE users SET member_level = 3 WHERE username = 'brl-blocker'");
        assertThat(page(member("brl-blocker"), path)).contains(menu);

        siteSettings().set(PointSettings.ENABLED_KEY, true);
        siteSettings().set(BlockRules.MIN_POINTS_KEY, 100);
        assertThat(page(member("brl-blocker"), path)).as("no points").doesNotContain(menu);
        assertThat(page(member("brl-blocker"), "/my/blocks")).contains("포인트 100점 이상");
        jdbcTemplate.update("UPDATE users SET points = 100 WHERE username = 'brl-blocker'");
        assertThat(page(member("brl-blocker"), path)).contains(menu);
        assertThat(location(submitForm(member("brl-blocker"), "/my/blocks", "/my/blocks", Map.of("nickname", "규칙가"))))
                .isEqualTo("/my/blocks?blocked");
    }

    @Test
    void blocksAreCountedOverThePeriodAndTheListHasAMaximum() throws Exception {
        siteSettings().set(BlockRules.PERIOD_DAYS_KEY, 1);
        siteSettings().set(BlockRules.PERIOD_LIMIT_KEY, 1);
        var blocker = member("brl-blocker");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙가"))))
                .isEqualTo("/my/blocks?blocked");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks/" + key("brl-a") + "/delete", Map.of())))
                .as("unblocking does not give the block back").isEqualTo("/my/blocks?unblocked");
        assertThat(page(blocker, "/my/blocks")).contains("1일에 1번까지", "지금은 차단 조건을 채우지 못해");
        assertThat(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙나")).body())
                .contains("지금은 회원을 차단할 수 없습니다.");

        siteSettings().set(BlockRules.PERIOD_LIMIT_KEY, 0);
        siteSettings().set(BlockRules.MAX_BLOCKS_KEY, 2);
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙나"))))
                .isEqualTo("/my/blocks?blocked");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙다"))))
                .isEqualTo("/my/blocks?blocked");
        assertThat(page(blocker, "/my/blocks")).contains("한 번에 2명까지", "지금은 차단 조건을 채우지 못해");
        var token = appToken("brl-blocker", PASSWORD);
        assertThat(appCall("GET", "/api/v1/messages/blocks/allowed", token, null).body())
                .contains("\"allowed\":false", "한 번에 2명까지");
        assertThat(appCall("POST", "/api/v1/messages/blocks", token, "{\"nickname\":\"규칙가\"}").statusCode())
                .isEqualTo(403);
    }

    @Test
    void nobodyBlocksAnAdministrator() throws Exception {
        long id = write(member("brl-b"), board, "나의 글", "본문");
        var page = page(member("brl-blocker"), "/boards/brl_free/" + id);
        assertThat(page).contains("data-member-block=\"/members/" + key("brl-b") + "/block\"");
        assertThat(block("규칙관리자")).as("the form shows the error").isEqualTo(200);
        assertThat(submitForm(member("brl-blocker"), "/my/blocks", "/my/blocks", Map.of("nickname", "규칙관리자")).body())
                .contains(BlockLimits.ADMINISTRATOR);
        var token = appToken("brl-blocker", PASSWORD);
        assertThat(appCall("GET", "/api/v1/messages/blocks/allowed?member=" + key("brl-admin"), token, null).body())
                .contains("\"allowed\":false");
        assertThat(appCall("GET", "/api/v1/messages/blocks/allowed?member=" + key("brl-b"), token, null).body())
                .contains("\"allowed\":true");
    }

    @Test
    void liftingABlockWaitsSomeDaysAndCostsPoints() throws Exception {
        siteSettings().set(BlockRules.UNBLOCK_DAYS_KEY, 7);
        var blocker = member("brl-blocker");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙가"))))
                .isEqualTo("/my/blocks?blocked");
        var key = key("brl-a");
        assertThat(page(blocker, "/my/blocks")).contains("차단하고 7일이 지나야 풀 수 있음", "부터 풀 수 있음")
                .doesNotContain("/my/blocks/" + key + "/delete");
        assertThat(submitForm(blocker, "/my/blocks", "/my/blocks/" + key + "/delete", Map.of()).body())
                .contains("차단하고 7일이 지나야 풀 수 있습니다.");
        assertThat(appCall("DELETE", "/api/v1/messages/blocks/" + key, appToken("brl-blocker", PASSWORD), null).statusCode())
                .isEqualTo(403);

        jdbcTemplate.update("UPDATE message_blocks SET created_at = ? WHERE blocked_id = (SELECT id FROM users WHERE username = 'brl-a')",
                Timestamp.from(Instant.now().minusSeconds(8L * 24 * 3600)));
        siteSettings().set(PointSettings.ENABLED_KEY, true);
        siteSettings().set(BlockRules.UNBLOCK_POINTS_KEY, 100);
        jdbcTemplate.update("UPDATE users SET points = 50 WHERE username = 'brl-blocker'");
        var list = page(blocker, "/my/blocks");
        assertThat(list).contains("차단을 풀 때 포인트 100점", "/my/blocks/" + key + "/delete", "포인트 100점이 빠집니다.");
        assertThat(submitForm(blocker, "/my/blocks", "/my/blocks/" + key + "/delete", Map.of()).body())
                .as("too few points").contains("포인트가 부족합니다.");
        jdbcTemplate.update("UPDATE users SET points = 150 WHERE username = 'brl-blocker'");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks/" + key + "/delete", Map.of())))
                .isEqualTo("/my/blocks?unblocked");
        assertThat(jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = 'brl-blocker'", Long.class))
                .isEqualTo(50L);
    }
}
