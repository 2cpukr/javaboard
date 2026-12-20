package com.javaboard.config;

import com.javaboard.config.DatabaseTimeouts.Limits;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseTimeoutsTest {

    @Test
    void theLimitsAreGivenInMillisecondsAndNoneIsZero() {
        assertThat(new Limits(Duration.ofSeconds(30), Duration.ofSeconds(10)).sql())
                .isEqualTo("SET statement_timeout = 30000; SET lock_timeout = 10000");
        assertThat(new Limits(Duration.ZERO, Duration.ofSeconds(5)).sql())
                .isEqualTo("SET statement_timeout = 0; SET lock_timeout = 5000");
        assertThat(new Limits(null, Duration.ofSeconds(-1)).sql()).isEqualTo(Limits.NONE.sql());
    }

    @Test
    void theDefaultsAreThirtyAndTenSeconds() {
        assertThat(new DatabaseTimeouts().limits()).isEqualTo(new Limits(Duration.ofSeconds(30), Duration.ofSeconds(10)));
    }

    @Test
    void onlyAPostgresqlPoolIsLimited() {
        var timeouts = new DatabaseTimeouts();
        try (var postgresql = pool("jdbc:postgresql://127.0.0.1:5432/app_db"); var h2 = pool("jdbc:h2:mem:timeouts")) {
            assertThat(timeouts.postProcessAfterInitialization(postgresql, "dataSource")).isNotSameAs(postgresql);
            assertThat(timeouts.postProcessAfterInitialization(h2, "dataSource")).isSameAs(h2);
            assertThat(timeouts.postProcessAfterInitialization("another bean", "name")).isEqualTo("another bean");
        }
    }

    /** Never connects: the pool only opens connections when one is asked for. */
    private static HikariDataSource pool(String url) {
        var pool = new HikariDataSource();
        pool.setJdbcUrl(url);
        return pool;
    }
}
