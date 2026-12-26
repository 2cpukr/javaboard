package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V146 keeps every banner group in the one place it had. */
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

        flyway.target("146").ignoreMigrationPatterns("*:missing", "*:ignored").load().migrate();

        assertThat(jdbc.queryForList("SELECT banner_group_id || ' ' || slot FROM banner_group_slots ORDER BY banner_group_id", String.class))
                .containsExactly("7 HOME_TOP", "8 SIDEBAR_BOTTOM");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_name = 'banner_groups' "
                + "AND column_name = 'slot'", Integer.class)).isZero();
    }
}
