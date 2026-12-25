package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** V142 gives the popup menus their own sidebar group above the banners', keeping what administrators arranged. */
class V142PopupMenuGroupTest {

    private JdbcTemplate jdbc;

    /** A database at V141 with these sidebar groups, in order. */
    private Runnable site(String name, String... groups) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("141").load().migrate();
        for (int i = 0; i < groups.length; i++) {
            jdbc.update("INSERT INTO admin_menu_groups (name, sort_order, created_at, updated_at) "
                    + "VALUES (?, ?, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", groups[i], i);
        }
        return () -> flyway.target("142").load().migrate();
    }

    private void menus(String group, String... keys) {
        for (int i = 0; i < keys.length; i++) {
            jdbc.update("INSERT INTO admin_menu_positions (menu_key, group_id, sort_order, created_at, updated_at) "
                    + "VALUES (?, (SELECT id FROM admin_menu_groups WHERE name = ?), ?, "
                    + "TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00')", keys[i], group, i);
        }
    }

    private List<String> groups() {
        return jdbc.queryForList("SELECT name FROM admin_menu_groups ORDER BY sort_order, id", String.class);
    }

    private List<String> menusIn(String group) {
        return jdbc.queryForList("SELECT p.menu_key FROM admin_menu_positions p JOIN admin_menu_groups g ON g.id = p.group_id "
                + "WHERE g.name = ? ORDER BY p.sort_order, p.menu_key", String.class, group);
    }

    @Test
    void thePopupsGetTheirOwnGroupRightAboveTheBanners() {
        var migrate = site("v142-split", "통계", "배너 팝업", "관리자");
        menus("배너 팝업", "banner-groups", "banners", "popup-stats", "popups");
        migrate.run();
        assertThat(groups()).containsExactly("통계", "팝업", "배너", "관리자");
        assertThat(menusIn("팝업")).containsExactly("popup-stats", "popups");
        assertThat(menusIn("배너")).containsExactly("banner-groups", "banners");
    }

    @Test
    void aRenamedGroupKeepsItsNameAndAnExistingPopupGroupItsPlace() {
        var migrate = site("v142-renamed", "광고", "관리자");
        menus("광고", "banners", "popups", "popup-stats");
        migrate.run();
        assertThat(groups()).containsExactly("팝업", "광고", "관리자");
        assertThat(menusIn("팝업")).containsExactly("popups", "popup-stats");

        migrate = site("v142-taken", "배너", "배너 팝업", "팝업");
        menus("배너 팝업", "banners", "popups");
        migrate.run();
        assertThat(groups()).containsExactly("배너", "배너 팝업", "팝업");
        assertThat(menusIn("팝업")).containsExactly("popups");
    }

    @Test
    void popupsAlreadyMovedAndANewDatabaseAreLeftAlone() {
        var migrate = site("v142-moved", "사이트", "배너");
        menus("사이트", "popups");
        menus("배너", "banners", "popup-stats");
        migrate.run();
        assertThat(groups()).containsExactly("사이트", "배너");
        assertThat(menusIn("사이트")).containsExactly("popups");

        site("v142-new").run();
        assertThat(groups()).isEmpty();
    }
}
