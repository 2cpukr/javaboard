package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;

/** For tests of migrations that change where admin menus sit in the sidebar. */
abstract class AdminMenuMigrationTestSupport {

    JdbcTemplate jdbc;

    /** A database one version before {@code version} with these sidebar groups, in order; run it to apply that version. */
    Runnable site(int version, String name, String... groups) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target(String.valueOf(version - 1)).load().migrate();
        for (int i = 0; i < groups.length; i++) {
            jdbc.update("INSERT INTO admin_menu_groups (name, sort_order, created_at, updated_at) "
                    + "VALUES (?, ?, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", groups[i], i);
        }
        return () -> flyway.target(String.valueOf(version)).load().migrate();
    }

    /** Puts the menus in the group, in order. */
    void menus(String group, String... keys) {
        for (int i = 0; i < keys.length; i++) {
            jdbc.update("INSERT INTO admin_menu_positions (menu_key, group_id, sort_order, created_at, updated_at) "
                    + "VALUES (?, (SELECT id FROM admin_menu_groups WHERE name = ?), ?, "
                    + "TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", keys[i], group, i);
        }
    }

    List<String> groups() {
        return jdbc.queryForList("SELECT name FROM admin_menu_groups ORDER BY sort_order, id", String.class);
    }

    List<String> menusIn(String group) {
        return jdbc.queryForList("SELECT p.menu_key FROM admin_menu_positions p JOIN admin_menu_groups g ON g.id = p.group_id "
                + "WHERE g.name = ? ORDER BY p.sort_order, p.menu_key", String.class, group);
    }

    /** Lets an administrator do something on a menu. */
    void rule(String menu, String action, String admin) {
        jdbc.update("INSERT INTO acl_policies (resource_type, resource_key, action, subject_type, subject_key, effect, "
                + "priority, created_at) VALUES ('ADMIN_MENU', ?, ?, 'ADMIN', ?, 'ALLOW', 100, TIMESTAMP '2026-01-01 00:00:00')",
                menu, action, admin);
    }

    /** Who may do what on a menu: "id action". */
    List<String> rules(String menu) {
        return jdbc.queryForList("SELECT CONCAT(subject_key, ' ', action) FROM acl_policies "
                + "WHERE resource_type = 'ADMIN_MENU' AND resource_key = ? ORDER BY subject_key, action", String.class, menu);
    }
}
