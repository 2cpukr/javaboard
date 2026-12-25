package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** V140 splits a site's group "출석·미니 게임" in two, keeping the values and the order administrators chose. */
class V140MiniGamesSettingGroupTest {

    private JdbcTemplate jdbc;

    /** A database at V139 with these groups, in order. */
    private Runnable site(String name, String... groups) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("139").load().migrate();
        for (int i = 0; i < groups.length; i++) {
            jdbc.update("INSERT INTO site_setting_groups (name, sort_order, created_at, updated_at) "
                    + "VALUES (?, ?, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", groups[i], i);
        }
        return () -> flyway.target("140").load().migrate();
    }

    private void settings(String group, String... keys) {
        for (int i = 0; i < keys.length; i++) {
            jdbc.update("DELETE FROM site_settings WHERE setting_key = ?", keys[i]);
            jdbc.update("INSERT INTO site_settings (setting_key, setting_value, value_type, group_id, sort_order, updated_at) "
                    + "VALUES (?, ?, 'STRING', (SELECT id FROM site_setting_groups WHERE name = ?), ?, TIMESTAMP '2026-01-01 00:00:00')",
                    keys[i], "값 " + keys[i], group, i);
        }
    }

    private List<String> groups() {
        return jdbc.queryForList("SELECT name FROM site_setting_groups ORDER BY sort_order, id", String.class);
    }

    private List<String> keysIn(String group) {
        return jdbc.queryForList("SELECT s.setting_key FROM site_settings s JOIN site_setting_groups g ON g.id = s.group_id "
                + "WHERE g.name = ? ORDER BY s.sort_order, s.setting_key", String.class, group);
    }

    @Test
    void theMiniGamesGetTheirOwnGroupRightAfterAttendance() {
        var migrate = site("v140-split", "포인트", "출석·미니 게임", "로그인·계정 보안", "회원");
        settings("출석·미니 게임", "attendance.mode", "minigame.snail.max_bet", "attendance.enabled",
                "minigame.comment_bot.enabled", "minigame.snail.enabled");
        settings("회원", "minigame.snail.snails");

        migrate.run();

        assertThat(groups()).containsExactly("포인트", "출석체크", "미니 게임", "로그인·계정 보안", "회원");
        assertThat(keysIn("출석체크")).containsExactly("attendance.mode", "attendance.enabled");
        assertThat(keysIn("미니 게임")).containsExactly("minigame.snail.max_bet", "minigame.comment_bot.enabled",
                "minigame.snail.enabled");
        assertThat(keysIn("회원")).as("moved there by an administrator").containsExactly("minigame.snail.snails");
        assertThat(jdbc.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'attendance.mode'",
                String.class)).isEqualTo("값 attendance.mode");
    }

    @Test
    void namesAlreadyTakenAndARenamedGroupAreLeftAlone() {
        var migrate = site("v140-taken", "출석체크", "출석·미니 게임", "미니 게임");
        settings("출석·미니 게임", "attendance.mode", "minigame.snail.enabled");
        migrate.run();
        assertThat(groups()).containsExactly("출석체크", "출석·미니 게임", "미니 게임");
        assertThat(keysIn("미니 게임")).containsExactly("minigame.snail.enabled");

        migrate = site("v140-renamed", "놀이", "회원");
        settings("놀이", "attendance.mode", "minigame.snail.enabled");
        migrate.run();
        assertThat(groups()).containsExactly("놀이", "회원");
        assertThat(keysIn("놀이")).containsExactly("attendance.mode", "minigame.snail.enabled");
    }

    @Test
    void aNewDatabaseHasNothingToSplit() {
        site("v140-new").run();
        assertThat(groups()).isEmpty();
    }
}
