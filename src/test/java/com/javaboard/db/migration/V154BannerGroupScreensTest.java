package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.domain.banner.BannerSpot;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** V154 puts a banner group in its places on each kind of screen apart, and leaves it where it showed. */
class V154BannerGroupScreensTest {

    @Test
    void groupsStayOnEveryScreenThatHasTheirPlaces() {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v154-screens;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("152").load().migrate();
        String at = "TIMESTAMP '2026-01-01 00:00:00'";
        jdbc.update("INSERT INTO banner_groups (id, code, name, created_at, updated_at) VALUES (7, 'every', '모두', " + at + ", " + at + ")");
        for (var slot : BannerSlot.values()) {
            jdbc.update("INSERT INTO banner_group_slots (banner_group_id, slot) VALUES (7, ?)", slot.name());
        }

        flyway.target("154").load().migrate();

        assertThat(jdbc.queryForList("SELECT slot || ':' || screen FROM banner_group_slots", String.class)).containsExactlyInAnyOrderElementsOf(
                Arrays.stream(BannerSlot.values()).flatMap(slot -> BannerSpot.everywhere(slot).stream()).map(BannerSpot::toString).toList());
        // One screen's place goes alone.
        jdbc.update("DELETE FROM banner_group_slots WHERE slot = 'HOME_TOP' AND screen = 'PHONE'");
        assertThat(jdbc.queryForList("SELECT screen FROM banner_group_slots WHERE slot = 'HOME_TOP'", String.class))
                .containsExactlyInAnyOrder("PC", "APP");
    }
}
