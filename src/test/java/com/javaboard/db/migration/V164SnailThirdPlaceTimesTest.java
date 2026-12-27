package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V164 turns the snail race's third-place points into times the bet and leaves the first two as the site set them. */
class V164SnailThirdPlaceTimesTest {

    private String thirdTimesAfter(String name, String thirdPoints) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("163").load().migrate();
        for (var setting : new String[][]{{"first_times", "3"}, {"second_times", "2"}, {"third_points", thirdPoints}}) {
            jdbc.update("INSERT INTO site_settings (setting_key, setting_value, value_type, updated_at) "
                    + "VALUES (?, ?, 'NUMBER', TIMESTAMP '2026-01-01 00:00:00')", "minigame.snail." + setting[0], setting[1]);
        }
        flyway.target("164").load().migrate();
        assertThat(jdbc.queryForList("SELECT setting_value FROM site_settings WHERE setting_key LIKE 'minigame.snail.%' "
                + "AND value_type = 'DECIMAL' ORDER BY setting_key", String.class)).hasSize(3).startsWith("3", "2");
        return jdbc.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'minigame.snail.third_times'",
                String.class);
    }

    @Test
    void pointsBecomeHalfTheBetAndNothingStaysNothing() {
        assertThat(thirdTimesAfter("v164-points", "50")).isEqualTo("0.5");
        assertThat(thirdTimesAfter("v164-none", "0")).isEqualTo("0");
    }
}
