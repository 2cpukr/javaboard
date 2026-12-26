package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** V144 moves the boxes of the two home columns into home.rows and drops their settings. */
class V144HomeRowsOnlyTest {

    private JdbcTemplate jdbc;

    /** home.rows after the migration of a site with these settings (null: no such row); the old rows are gone. */
    private String rowsAfter(String name, Map<String, String> settings) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")), new V144__Home_rows_only());
        flyway.target("143").load().migrate();
        settings.forEach((key, value) -> jdbc.update("INSERT INTO site_settings (setting_key, setting_value, sort_order, updated_at) "
                + "VALUES (?, ?, 7, TIMESTAMP '2026-01-01 00:00:00')", key, value));
        flyway.target("144").load().migrate();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM site_settings WHERE setting_key IN ('home.left', 'home.right')",
                Long.class)).isZero();
        return jdbc.queryForList("SELECT setting_value FROM site_settings WHERE setting_key = 'home.rows'", String.class)
                .stream().findFirst().orElse(null);
    }

    @Test
    void theColumnsBecomeRows() {
        assertThat(rowsAfter("v144-columns", Map.of("home.rows", "", "home.left", "recent 20\nfree", "home.right", "qna\n\nbanner:side\nmarket")))
                .isEqualTo("recent 20 | qna\nfree | banner:side\n| market");
        assertThat(rowsAfter("v144-left", Map.of("home.rows", "", "home.left", "recent\nfree", "home.right", "")))
                .isEqualTo("recent |\nfree |");
    }

    @Test
    void aSiteFromBeforeTheRowsGetsTheirSetting() {
        assertThat(rowsAfter("v144-old", Map.of("home.left", "", "home.right", "qna"))).isEqualTo("| qna");
        assertThat(jdbc.queryForObject("SELECT sort_order FROM site_settings WHERE setting_key = 'home.rows'", Integer.class)).isEqualTo(7);
    }

    @Test
    void writtenRowsAndTheDefaultPageStay() {
        assertThat(rowsAfter("v144-rows", Map.of("home.rows", "gallery 8", "home.left", "recent", "home.right", "qna"))).isEqualTo("gallery 8");
        assertThat(rowsAfter("v144-default", Map.of("home.rows", "", "home.left", "", "home.right", ""))).isEmpty();
        assertThat(rowsAfter("v144-new", Map.of())).isNull();
    }
}
