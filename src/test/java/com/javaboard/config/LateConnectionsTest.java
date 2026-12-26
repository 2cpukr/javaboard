package com.javaboard.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** A transaction that runs no statement takes no database connection. */
class LateConnectionsTest {

    @Test
    void aTransactionTakesItsConnectionWithItsFirstStatement() {
        try (var pool = new HikariDataSource()) {
            pool.setJdbcUrl("jdbc:h2:mem:late-connections");
            var late = (DataSource) new LateConnections().postProcessAfterInitialization(pool, "dataSource");
            var transaction = new TransactionTemplate(new JdbcTransactionManager(late));
            transaction.setReadOnly(true);
            transaction.executeWithoutResult(status -> assertThat(pool.getHikariPoolMXBean()).as("pool not even started").isNull());
            transaction.executeWithoutResult(status -> {
                assertThat(new JdbcTemplate(late).queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
                assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isEqualTo(1);
            });
            assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
        }
    }

    @Test
    void itGoesAroundThePoolsOtherWrappers() {
        assertThat(new LateConnections().getOrder()).isGreaterThan(new SpareConnections().getOrder())
                .isGreaterThan(new StatementWatch().getOrder()).isGreaterThan(new DatabaseTimeouts().getOrder());
        assertThat(new LateConnections().postProcessAfterInitialization("another bean", "name")).isEqualTo("another bean");
    }
}
