package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V187 adds the visitors' inquiry form to the stored Turnstile places, also to an empty list, and keeps the rest. */
class V187GuestInquiryCheckTest {

    @Test
    void storedListsGetTheNewPlace() {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v187;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("186").load().migrate();
        for (var setting : new String[][]{{"places", "REGISTER,LOGIN"}, {"fail_open_places", ""}, {"site_key", "key"}}) {
            jdbc.update("INSERT INTO site_settings (setting_key, setting_value, value_type, updated_at) "
                    + "VALUES (?, ?, 'STRING', TIMESTAMP '2026-01-01 00:00:00')", "turnstile." + setting[0], setting[1]);
        }
        flyway.target("187").load().migrate();
        assertThat(jdbc.queryForList("SELECT setting_value FROM site_settings WHERE setting_key LIKE 'turnstile.%' "
                + "ORDER BY setting_key", String.class))
                .containsExactly("GUEST_INQUIRY", "REGISTER,LOGIN,GUEST_INQUIRY", "key");
    }
}
