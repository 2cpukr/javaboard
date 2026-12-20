package com.javaboard.db;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The statement and lock limits ({@code config/DatabaseTimeouts}) on a real PostgreSQL: a slow statement and a
 * statement waiting for a lock are cancelled and their connection works again, and the migrations ran without the
 * limits. Opt-in like {@link PostgresFlywayMigrationTest} ({@code JAVABOARD_PG_TEST_URL}), in its own schema.
 */
@EnabledIfEnvironmentVariable(named = "JAVABOARD_PG_TEST_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.create-schemas=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "javaboard.db.statement-timeout=1s",
        "javaboard.db.lock-timeout=500ms"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresDatabaseTimeoutsTest {

    static final String SCHEMA = PostgresTestSchema.name();

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactions;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresTestSchema.register(registry, SCHEMA);
    }

    @AfterAll
    void dropSchema() {
        PostgresTestSchema.drop(jdbc, SCHEMA);
    }

    @Test
    void aSlowStatementIsCancelledAndTheConnectionWorksAgain() {
        assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("1s");

        assertThatThrownBy(() -> jdbc.queryForObject("select pg_sleep(5)", Object.class))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("statement timeout");

        assertThat(jdbc.queryForObject("select 1", Integer.class)).isEqualTo(1);
    }

    @Test
    void aStatementWaitingForALockGivesUp() throws Exception {
        assertThat(jdbc.queryForObject("show lock_timeout", String.class)).isEqualTo("500ms");
        jdbc.execute("create table timeout_probe (id int primary key, note varchar(10))");
        jdbc.update("insert into timeout_probe (id, note) values (1, 'a')");
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var holder = Executors.newSingleThreadExecutor();
        try {
            holder.submit(() -> transactions.executeWithoutResult(status -> {
                jdbc.queryForList("select id from timeout_probe where id = 1 for update");
                locked.countDown();
                try {
                    release.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> jdbc.update("update timeout_probe set note = 'b' where id = 1"))
                    .isInstanceOf(DataAccessException.class).hasMessageContaining("lock timeout");
        } finally {
            release.countDown();
            holder.shutdown();
            assertThat(holder.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }
}
