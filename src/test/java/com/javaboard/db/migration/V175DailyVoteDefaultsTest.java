package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V175 moves the stored old defaults of the daily vote to the new ones and leaves what a site chose itself. */
class V175DailyVoteDefaultsTest {

    @Test
    void onlyTheOldDefaultsMove() {
        assertThat(after("v175-defaults", "3", "3", "3")).isEqualTo("1 10 10");
        assertThat(after("v175-chosen", "2", "5", "4")).isEqualTo("2 5 4");
    }

    /** Recommends a day, recommends to be hung, reports. */
    private String after(String name, String daily, String min, String reports) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("174").load().migrate();
        for (var setting : new String[][]{{"daily_recommends", daily}, {"min_recommends", min}, {"reports", reports}}) {
            jdbc.update("INSERT INTO site_settings (setting_key, setting_value, value_type, updated_at) "
                    + "VALUES (?, ?, 'NUMBER', TIMESTAMP '2026-01-01 00:00:00')", "minigame.vote." + setting[0], setting[1]);
        }
        flyway.target("175").load().migrate();
        return String.join(" ", jdbc.queryForList("SELECT setting_value FROM site_settings WHERE setting_key LIKE 'minigame.vote.%' "
                + "ORDER BY setting_key", String.class));
    }
}
