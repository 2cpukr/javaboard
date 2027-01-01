package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;

/** A site's settings groups before and after a migration that splits one of them. */
abstract class SettingGroupMigrationTestSupport {

    private final String before;
    private final String after;
    private JdbcTemplate jdbc;

    /** @param before the version the database starts at; {@code after} is the migration under test */
    SettingGroupMigrationTestSupport(String before, String after) {
        this.before = before;
        this.after = after;
    }

    /** A database at {@link #before} with these groups, in order; run it to migrate. */
    protected Runnable site(String name, String... groups) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target(before).load().migrate();
        for (int i = 0; i < groups.length; i++) {
            jdbc.update("INSERT INTO site_setting_groups (name, sort_order, created_at, updated_at) "
                    + "VALUES (?, ?, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", groups[i], i);
        }
        return () -> flyway.target(after).load().migrate();
    }

    protected void settings(String group, String... keys) {
        for (int i = 0; i < keys.length; i++) {
            setting(group, keys[i], "값 " + keys[i], i);
        }
    }

    /** One setting with this value, in place of the one a migration stored. */
    protected void setting(String group, String key, String value, int order) {
        jdbc.update("DELETE FROM site_settings WHERE setting_key = ?", key);
        jdbc.update("INSERT INTO site_settings (setting_key, setting_value, value_type, group_id, sort_order, updated_at) "
                + "VALUES (?, ?, 'STRING', (SELECT id FROM site_setting_groups WHERE name = ?), ?, TIMESTAMP '2026-01-01 00:00:00')",
                key, value, group, order);
    }

    protected List<String> groups() {
        return jdbc.queryForList("SELECT name FROM site_setting_groups ORDER BY sort_order, id", String.class);
    }

    protected List<String> keysIn(String group) {
        return jdbc.queryForList("SELECT s.setting_key FROM site_settings s JOIN site_setting_groups g ON g.id = s.group_id "
                + "WHERE g.name = ? ORDER BY s.sort_order, s.setting_key", String.class, group);
    }

    protected String value(String key) {
        return jdbc.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, key);
    }
}
