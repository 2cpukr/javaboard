package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V150 gives posts a place of their own and leaves the site as it was: what was set for the list is set for posts too. */
class V150BannerTopOfPostsTest {

    @Test
    void postsKeepWhatWasAboveThem() {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v150-posts;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("147").load().migrate();
        String at = "TIMESTAMP '2026-01-01 00:00:00'";
        jdbc.update("INSERT INTO banner_groups (id, code, name, created_at, updated_at) VALUES "
                + "(7, 'both', '둘', " + at + ", " + at + "), (8, 'side', '옆', " + at + ", " + at + ")");
        jdbc.update("INSERT INTO banner_group_slots (banner_group_id, slot) VALUES (7, 'HOME_TOP'), (7, 'BOARD_TOP'), (8, 'SIDEBAR_BOTTOM')");
        set(jdbc, "banner.slots_off", "HOME_TOP,BOARD_TOP");
        set(jdbc, "banner.slots_fixed", "SIDEBAR_BOTTOM");
        set(jdbc, "banner.hover_effects", "BOARD_TOP=zoom,HOME_TOP=lift");

        flyway.target("150").load().migrate();

        assertThat(jdbc.queryForList("SELECT banner_group_id || ' ' || slot FROM banner_group_slots ORDER BY banner_group_id, slot", String.class))
                .containsExactly("7 ARTICLE_TOP", "7 BOARD_TOP", "7 HOME_TOP", "8 SIDEBAR_BOTTOM");
        assertThat(jdbc.queryForList("SELECT setting_value FROM site_settings WHERE setting_key LIKE 'banner.%' ORDER BY setting_key", String.class))
                .containsExactly("BOARD_TOP=zoom,ARTICLE_TOP=zoom,HOME_TOP=lift", "SIDEBAR_BOTTOM", "HOME_TOP,BOARD_TOP,ARTICLE_TOP");
    }

    private static void set(JdbcTemplate jdbc, String key, String value) {
        jdbc.update("DELETE FROM site_settings WHERE setting_key = ?", key);
        jdbc.update("INSERT INTO site_settings (setting_key, setting_value) VALUES (?, ?)", key, value);
    }
}
