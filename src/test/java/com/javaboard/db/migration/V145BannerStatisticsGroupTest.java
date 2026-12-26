package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V145 writes the group on the days counted before it (a deleted banner's too) and gives banners even shares. */
class V145BannerStatisticsGroupTest {

    @Test
    void daysCountedBeforeGetTheirBannersGroup() {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v145-groups;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("143").load().migrate();
        String at = "TIMESTAMP '2026-01-01 00:00:00'";
        jdbc.update("INSERT INTO banner_groups (id, code, name, slot, created_at, updated_at) "
                + "VALUES (7, 'top', '위 광고', 'HOME_TOP', " + at + ", " + at + ")");
        jdbc.update("INSERT INTO banners (id, banner_group_id, name, banner_type, created_at, updated_at) "
                + "VALUES (1, 7, '배너', 'IMAGE', " + at + ", " + at + ")");
        jdbc.update("INSERT INTO deleted_banners (banner_id, name, group_name, banner_type, deleted_at) "
                + "VALUES (2, '지운 배너', '옛 광고', 'IMAGE', " + at + ")");
        for (int banner = 1; banner <= 3; banner++) {
            jdbc.update("INSERT INTO banner_daily_stats (banner_id, stat_date, impressions) VALUES (?, DATE '2026-01-01', 5)", banner);
        }

        flyway.target("145").ignoreMigrationPatterns("*:missing", "*:ignored").load().migrate();

        assertThat(jdbc.queryForList("SELECT group_name FROM banner_daily_stats ORDER BY banner_id", String.class))
                .containsExactly("위 광고", "옛 광고", null);
        assertThat(jdbc.queryForList("SELECT banner_group_id FROM banner_daily_stats ORDER BY banner_id", Long.class))
                .containsExactly(7L, null, null);
        assertThat(jdbc.queryForObject("SELECT show_share FROM banners", Integer.class)).isEqualTo(50);
    }
}
