package com.javaboard.controller.message;

import com.javaboard.controller.board.BoardWebTest;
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
        members(Map.of("brl-blocker", "규칙막는이", "brl-a", "규칙가", "brl-b", "규칙나", "brl-c", "규칙다", "brl-d", "규칙라",
                "brl-admin", "규칙관리자"));
        adminUserRepository.save(new AdminUser(userRepository.findByUsername("brl-admin").orElseThrow(), AdminRole.ADMIN));
        var group = openGroup("brl_group", "막기 시험 그룹");
        board = board(group, "brl_free", "막기 시험 자유", true);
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
        assertThat(blocks).contains("차단 규칙", "가입한 지 90일이 지나야 차단할 수 있습니다.", "레벨 2 이상이어야", "관리자는 차단할 수 없습니다.",
                "지금은 차단 규칙을 채우지 못해").doesNotContain("name=\"nickname\"");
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
        assertThat(page(member("brl-blocker"), "/my/blocks")).contains("포인트가 100점 이상 있어야");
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
        assertThat(page(blocker, "/my/blocks")).contains("1일에 1번까지 차단할 수 있습니다.", "지금은 차단 규칙을 채우지 못해");
        assertThat(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙나")).body())
                .contains("지금은 회원을 차단할 수 없습니다.");

        siteSettings().set(BlockRules.PERIOD_LIMIT_KEY, 0);
        siteSettings().set(BlockRules.MAX_BLOCKS_KEY, 2);
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙나"))))
                .isEqualTo("/my/blocks?blocked");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙다"))))
                .isEqualTo("/my/blocks?blocked");
        assertThat(page(blocker, "/my/blocks")).contains("최대 2명까지", "지금은 차단 규칙을 채우지 못해");
        var token = appToken("brl-blocker", PASSWORD);
        assertThat(appCall("GET", "/api/v1/messages/blocks/allowed", token, null).body())
                .contains("\"allowed\":false", "최대 2명까지");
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
    void blockingCostsPointsWhenPointsAreOnAndLiftingIsFree() throws Exception {
        siteSettings().set(PointSettings.ENABLED_KEY, true);
        siteSettings().set(BlockRules.BLOCK_POINTS_KEY, 100);
        long id = write(member("brl-d"), board, "라의 글", "본문");
        var menu = "data-member-block=\"/members/" + key("brl-d") + "/block\"";
        var blocker = member("brl-blocker");
        jdbcTemplate.update("UPDATE users SET points = 99 WHERE username = 'brl-blocker'");
        assertThat(page(blocker, "/boards/brl_free/" + id)).as("too few points").doesNotContain(menu);
        jdbcTemplate.update("UPDATE users SET points = 150 WHERE username = 'brl-blocker'");
        assertThat(page(blocker, "/boards/brl_free/" + id)).contains(menu);
        assertThat(page(blocker, "/my/blocks")).contains("한 명을 차단할 때 포인트 100점이 빠집니다.", "포인트 100점이 빠집니다.\"",
                "차단은 언제든 바로 풀 수 있지만, 낸 포인트와 차단 횟수는 돌려받지 못합니다");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙라"))))
                .isEqualTo("/my/blocks?blocked");
        assertThat(jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = 'brl-blocker'", Long.class))
                .isEqualTo(50L);
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks/" + key("brl-d") + "/delete", Map.of())))
                .isEqualTo("/my/blocks?unblocked");
        assertThat(jdbcTemplate.queryForObject("SELECT points FROM users WHERE username = 'brl-blocker'", Long.class))
                .as("lifting is free").isEqualTo(50L);
        assertThat(appCall("GET", "/api/v1/messages/blocks/allowed", appToken("brl-blocker", PASSWORD), null).body())
                .as("the app asks before blocking").contains("\"enabled\":true", "\"cost\":100");
    }

    @Test
    void turnedOffNobodyBlocksButBlocksStayAndMayBeLifted() throws Exception {
        long id = write(member("brl-b"), board, "나의 다른 글", "나의 본문");
        var blocker = member("brl-blocker");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙나"))))
                .isEqualTo("/my/blocks?blocked");
        siteSettings().set(BlockRules.ENABLED_KEY, false);
        var path = "/boards/brl_free/" + id;
        assertThat(page(blocker, path)).as("the block stays").contains("차단한 회원의 글입니다.", "data-member-block=\"/my/blocks\"");
        var blocks = page(blocker, "/my/blocks");
        assertThat(blocks).contains("지금은 회원 차단을 쓰지 않아", "/my/blocks/" + key("brl-b") + "/delete")
                .doesNotContain("name=\"nickname\"", "차단 규칙");
        assertThat(page(blocker, "/my/profile")).as("a block to lift").contains("id=\"my-blocks-link\"");
        assertThat(submitForm(blocker, "/my/blocks", "/my/blocks", Map.of("nickname", "규칙가")).body())
                .contains(BlockLimits.OFF);
        assertThat(appCall("GET", "/api/v1/app", null, null).body()).contains("\"memberBlocks\":false");
        assertThat(appCall("GET", "/api/v1/messages/blocks/allowed", appToken("brl-blocker", PASSWORD), null).body())
                .contains("\"enabled\":false", "\"allowed\":false");
        assertThat(page(member("brl-c"), "/my/profile")).as("nobody to lift").doesNotContain("my-blocks-link");
        long other = write(member("brl-a"), board, "가의 다른 글", "본문");
        assertThat(page(blocker, "/boards/brl_free/" + other)).doesNotContain("data-member-block=\"/members/");
        assertThat(location(submitForm(blocker, "/my/blocks", "/my/blocks/" + key("brl-b") + "/delete", Map.of())))
                .isEqualTo("/my/blocks?unblocked");
        assertThat(page(blocker, "/my/profile")).doesNotContain("my-blocks-link");
    }
}
