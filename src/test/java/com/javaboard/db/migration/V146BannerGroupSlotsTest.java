package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V146 keeps every banner group in the one place it had, and gives the days counted before that place. */
class V146BannerGroupSlotsTest {

    @Test
    void groupsKeepTheirPlace() {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v146-slots;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("143").load().migrate();
        String at = "TIMESTAMP '2026-01-01 00:00:00'";
        jdbc.update("INSERT INTO banner_groups (id, code, name, slot, created_at, updated_at) VALUES "
                + "(7, 'top', '위', 'HOME_TOP', " + at + ", " + at + "), (8, 'side', '옆', 'SIDEBAR_BOTTOM', " + at + ", " + at + ")");

        flyway.target("145").ignoreMigrationPatterns("*:missing", "*:ignored").load().migrate();
        for (var group : new Integer[]{7, 8, null}) { // The last one's group was deleted.
            jdbc.update("INSERT INTO banner_daily_stats (banner_id, stat_date, impressions, banner_group_id) VALUES (?, DATE '2026-01-01', 5, ?)",
                    group == null ? 9 : group, group);
        }

        flyway.target("146").ignoreMigrationPatterns("*:missing", "*:ignored").load().migrate();

        assertThat(jdbc.queryForList("SELECT banner_group_id || ' ' || slot FROM banner_group_slots ORDER BY banner_group_id", String.class))
                .containsExactly("7 HOME_TOP", "8 SIDEBAR_BOTTOM");
        assertThat(jdbc.queryForList("SELECT banner_id || ' ' || slot || ' ' || impressions FROM banner_daily_stats ORDER BY banner_id", String.class))
                .containsExactly("7 HOME_TOP 5", "8 SIDEBAR_BOTTOM 5", "9  5");
        // The same banner and day count apart in another place.
        jdbc.update("INSERT INTO banner_daily_stats (banner_id, stat_date, slot) VALUES (7, DATE '2026-01-01', 'BOARD_TOP')");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_name = 'banner_groups' "
                + "AND column_name = 'slot'", Integer.class)).isZero();
    }
}
