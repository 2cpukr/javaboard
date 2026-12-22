package com.javaboard.db;

import com.javaboard.config.DatabaseTimeouts;
import com.javaboard.domain.slowquery.SlowQuery;
import com.javaboard.domain.slowquery.SlowQueryKind;
import com.javaboard.repository.slowquery.SlowQueryRepository;
import com.javaboard.service.slowquery.SlowQueryLog;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.system.DatabaseTimeoutSettings;
import com.javaboard.service.system.HealthCheck;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The statement and lock limits ({@code config/DatabaseTimeouts}) on a real PostgreSQL: the site settings' limits
 * are on every connection after the migrations (which ran without), a changed limit applies to connections already
 * in the pool, and a slow statement and a statement waiting for a lock are cancelled, their connection works again
 * and the slow query records ({@code service/slowquery}) keep each with its kind. Opt-in like {@link PostgresFlywayMigrationTest} ({@code JAVABOARD_PG_TEST_URL}), in its own schema.
 */
@EnabledIfEnvironmentVariable(named = "JAVABOARD_PG_TEST_URL", matches = ".+")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.create-schemas=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        // The test sets the limits itself; the settings are not read again meanwhile.
        "javaboard.db.timeout-refresh=1h"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresDatabaseTimeoutsTest {

    static final String SCHEMA = PostgresTestSchema.name();

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private DatabaseTimeouts timeouts;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private DatabaseTimeoutSettings settingsReader;

    @Autowired
    private SlowQueryLog slowQueries;

    @Autowired
    private SlowQueryRepository slowQueryRows;

    /** The record of the one statement of that kind the slow query log kept (it is written to the monthly partition). */
    private SlowQuery recorded(SlowQueryKind kind) {
        slowQueries.flush();
        return slowQueryRows.findAll().stream().filter(row -> row.getKind() == kind).reduce((first, last) -> last).orElseThrow();
    }

    @Test
    void aDatabaseThatRefusesWritesIsToldFromOneThatTakesThem() throws Exception {
        try (var connection = dataSource.getConnection()) {
            var one = new HealthCheck(new JdbcTemplate(new SingleConnectionDataSource(connection, true)));
            assertThat(one.database()).isEqualTo(HealthCheck.Database.OK);
            new JdbcTemplate(new SingleConnectionDataSource(connection, true)).execute("SET default_transaction_read_only = on");
            assertThat(one.database()).isEqualTo(HealthCheck.Database.READ_ONLY);
            new JdbcTemplate(new SingleConnectionDataSource(connection, true)).execute("RESET default_transaction_read_only");
        }
    }

    @Test
    void theSettingsLimitsAreOnEveryConnectionAndASavedOneAppliesAtOnce() throws Exception {
        // More than the pool holds at once would not show more: every idle connection is asked.
        var pool = dataSource.unwrap(com.zaxxer.hikari.HikariDataSource.class);
        for (int i = 0; i < pool.getMaximumPoolSize() * 2; i++) {
            assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("30s");
            assertThat(jdbc.queryForObject("show lock_timeout", String.class)).isEqualTo("10s");
        }

        save("45");
        try {
            for (int i = 0; i < pool.getMaximumPoolSize() * 2; i++) {
                assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("45s");
            }
            timeouts.withoutLimits(() -> assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("0"));
            assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("45s");
        } finally {
            save("30");
        }
    }

    /** As the settings screen saves it: the row, then the event listeners hear after the commit. */
    private void save(String seconds) {
        assertThat(jdbc.update("update site_settings set setting_value = ? where setting_key = ?", seconds,
                DatabaseTimeoutSettings.STATEMENT_KEY)).isEqualTo(1);
        settingsReader.onSaved(new SiteSettingChangedEvent(DatabaseTimeoutSettings.STATEMENT_KEY));
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresTestSchema.register(registry, SCHEMA);
    }

    @AfterEach
    void settingsLimits() {
        settingsReader.apply();
    }

    @AfterAll
    void dropSchema() {
        timeouts.use(DatabaseTimeouts.Limits.NONE);
        PostgresTestSchema.drop(jdbc, SCHEMA);
    }

    @Test
    void aSlowStatementIsCancelledAndTheConnectionWorksAgain() {
        timeouts.use(new DatabaseTimeouts.Limits(Duration.ofSeconds(1), Duration.ofMillis(500)));
        assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("1s");

        assertThatThrownBy(() -> jdbc.queryForObject("select pg_sleep(5)", Object.class))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("statement timeout");

        var record = recorded(SlowQueryKind.STATEMENT_TIMEOUT);
        assertThat(record.getStatement()).isEqualTo("select pg_sleep(5)");
        assertThat(record.getDurationMs()).isBetween(900L, 4000L);

        assertThat(jdbc.queryForObject("select 1", Integer.class)).isEqualTo(1);
    }

    @Test
    void aStatementWaitingForALockGivesUp() throws Exception {
        timeouts.use(new DatabaseTimeouts.Limits(Duration.ofSeconds(1), Duration.ofMillis(500)));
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

            var record = recorded(SlowQueryKind.LOCK_TIMEOUT);
            assertThat(record.getStatement()).isEqualTo("update timeout_probe set note = '?' where id = 1");
            assertThat(record.getOrigin()).isEqualTo("서버 내부 작업");
        } finally {
            release.countDown();
            holder.shutdown();
            assertThat(holder.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }
}
