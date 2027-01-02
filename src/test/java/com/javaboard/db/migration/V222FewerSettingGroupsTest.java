package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V222 on a site in use: the groups nothing is changed in become one, values stay, and what an administrator moved or
 * renamed is left alone. A site whose groups are not made yet gets none.
 */
class V222FewerSettingGroupsTest {

    private final JdbcTemplate jdbc;
    private final SingleConnectionDataSource dataSource;

    V222FewerSettingGroupsTest() {
        dataSource = new SingleConnectionDataSource("jdbc:h2:mem:v222-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void theGroupsNothingIsChangedInBecomeOneAndWhatAdministratorsArrangedStays() {
        migrate("221");
        jdbc.update("DELETE FROM site_settings");
        group("사이트 기본", 0, "site.title");
        group("게시판·검색", 1, "comment.order", "search.concurrent_limit", "board.count_cache_minutes");
        group("첨부·이미지", 2, "image.hotlink_block");
        group("내 그룹", 3, "attachment.thumbnail_concurrency", "attendance.hours");
        group("출석체크", 4, "attendance.enabled", "attendance.mode");
        group("AI", 5, "ai.models", "comment.page_size");
        group("봇 차단", 6, "seo.llms_txt", "seo.robots_txt");
        group("스로틀링", 7, "web.rate_limits", "traffic.visitor_cache_seconds");
        group("MCP", 8, "mcp.guest_enabled", "mcp.guest_rate_limits");
        group("기록", 9, "log.access_retention_months");
        group("알림", 10, "member.unread_sync_hours", "notification.retention_days");
        group("DB", 11, "db.slow_query_seconds");
        group("장터 토큰", 12, "twocpu.token_won");

        migrate("222");

        assertThat(jdbc.queryForList("SELECT name FROM site_setting_groups ORDER BY sort_order", String.class)).containsExactly(
                "사이트 기본", "글·댓글·검색", "첨부·이미지", "내 그룹", "AI", "스로틀링", "MCP", "기록", "알림", "서버·DB", "장터 토큰", "다른 화면의 설정");
        assertThat(in("사이트 기본")).containsExactly("site.title", "seo.llms_txt");
        assertThat(in("글·댓글·검색")).containsExactly("comment.order");
        assertThat(in("내 그룹")).as("moved there by hand").containsExactly("attachment.thumbnail_concurrency", "attendance.hours");
        assertThat(in("AI")).as("put there by hand").containsExactly("comment.page_size");
        assertThat(in("스로틀링")).containsExactly("web.rate_limits");
        assertThat(in("MCP")).as("changed on the settings screen").containsExactly("mcp.guest_rate_limits");
        assertThat(in("알림")).as("로그 보관 was renamed").containsExactly("notification.retention_days");
        assertThat(in("서버·DB")).containsExactly("db.slow_query_seconds", "traffic.visitor_cache_seconds",
                "search.concurrent_limit", "board.count_cache_minutes", "member.unread_sync_hours");
        assertThat(in("다른 화면의 설정")).containsExactly("ai.models", "attendance.enabled", "attendance.mode",
                "seo.robots_txt", "mcp.guest_enabled");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM site_settings WHERE setting_value = setting_key", Integer.class))
                .as("no value changed").isEqualTo(22);
        dataSource.destroy();
    }

    @Test
    void aSiteWithoutGroupsGetsNoneHere() {
        migrate("222");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM site_setting_groups", Integer.class)).isZero();
        dataSource.destroy();
    }

    private void migrate(String version) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul"))).target(version).load().migrate();
    }

    private void group(String name, int place, String... keys) {
        jdbc.update("INSERT INTO site_setting_groups (name, sort_order, created_at, updated_at) "
                + "VALUES (?, ?, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", name, place);
        for (int index = 0; index < keys.length; index++) {
            jdbc.update("INSERT INTO site_settings (setting_key, setting_value, value_type, group_id, sort_order, updated_at) "
                    + "VALUES (?, ?, 'STRING', (SELECT id FROM site_setting_groups WHERE name = ?), ?, TIMESTAMP '2026-01-01 00:00:00')",
                    keys[index], keys[index], name, index);
        }
    }

    private List<String> in(String group) {
        return jdbc.queryForList("SELECT setting_key FROM site_settings WHERE group_id = (SELECT id FROM site_setting_groups "
                + "WHERE name = ?) ORDER BY sort_order", String.class, group);
    }
}
