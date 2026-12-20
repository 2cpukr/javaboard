package com.javaboard.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseTimeoutsTest {

    @Test
    void aPostgresqlPoolSetsBothLimitsOnEveryNewConnection() {
        try (var pool = pool("jdbc:postgresql://127.0.0.1:5432/app_db")) {
            DatabaseTimeouts.apply(pool, Duration.ofSeconds(30), Duration.ofSeconds(10));

            assertThat(pool.getConnectionInitSql()).isEqualTo("SET statement_timeout = 30000; SET lock_timeout = 10000");
        }
    }

    @Test
    void oneLimitAloneLeavesTheOtherUnlimited() {
        assertThat(DatabaseTimeouts.initSql(Duration.ZERO, Duration.ofSeconds(5)))
                .contains("SET statement_timeout = 0; SET lock_timeout = 5000");
    }

    @Test
    void noLimitsMeansNothingIsRun() {
        try (var pool = pool("jdbc:postgresql://127.0.0.1:5432/app_db")) {
            DatabaseTimeouts.apply(pool, Duration.ZERO, null);

            assertThat(pool.getConnectionInitSql()).isNull();
        }
    }

    @Test
    void anotherDatabaseIsLeftAlone() {
        try (var pool = pool("jdbc:h2:mem:timeouts")) {
            DatabaseTimeouts.apply(pool, Duration.ofSeconds(30), Duration.ofSeconds(10));

            assertThat(pool.getConnectionInitSql()).isNull();
        }
    }

    @Test
    void aPoolWithItsOwnSetUpKeepsIt() {
        try (var pool = pool("jdbc:postgresql://127.0.0.1:5432/app_db")) {
            pool.setConnectionInitSql("SET search_path = site");
            DatabaseTimeouts.apply(pool, Duration.ofSeconds(30), Duration.ofSeconds(10));

            assertThat(pool.getConnectionInitSql()).isEqualTo("SET search_path = site");
        }
    }

    /** Never connects: the pool only opens connections when one is asked for. */
    private static HikariDataSource pool(String url) {
        var pool = new HikariDataSource();
        pool.setJdbcUrl(url);
        return pool;
    }
}
