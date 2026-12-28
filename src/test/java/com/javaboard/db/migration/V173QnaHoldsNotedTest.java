package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Questions with a reward from before V173 are noted once each, whatever their reward changed to; nothing else is. */
class V173QnaHoldsNotedTest {

    @Test
    void everyHeldRewardIsNotedOnce() {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:v173-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(dataSource);
        var v5 = new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul"));
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").javaMigrations(v5).target("172").load().migrate();
        jdbc.update("INSERT INTO users (username, password_hash) VALUES ('v173-asker', 'x')");
        long asker = jdbc.queryForObject("SELECT id FROM users WHERE username = 'v173-asker'", Long.class);
        entry(jdbc, asker, "QNA_HOLD", "7", -100, "2026-01-02 03:04:05");
        entry(jdbc, asker, "QNA_HOLD", "7", -50, "2026-02-02 03:04:05");
        entry(jdbc, asker, "QNA_HOLD", "8", -10, "2026-03-02 03:04:05");
        entry(jdbc, asker, "ARTICLE_READ", "9", -10, "2026-03-02 03:04:05");

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").javaMigrations(v5).load().migrate();
        assertThat(jdbc.queryForList("SELECT user_id || ':' || ref_type || ':' || ref_action || ':' || ref_id || ':' || EXTRACT(MONTH FROM created_at) "
                + "FROM point_once ORDER BY ref_id", String.class))
                .containsExactly(asker + ":ARTICLE:QNA_HOLD:7:1", asker + ":ARTICLE:QNA_HOLD:8:3");
    }

    private static void entry(JdbcTemplate jdbc, long user, String action, String ref, int points, String at) {
        jdbc.update("INSERT INTO point_histories (user_id, entry_type, description, delta_points, balance_after, ref_type, ref_action, ref_id, created_at) "
                + "VALUES (?, 'USE', 'test', ?, 0, 'ARTICLE', ?, ?, CAST(? AS TIMESTAMP))", user, points, action, ref, at);
    }
}
