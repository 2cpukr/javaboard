package com.javaboard.service.system;

import com.javaboard.service.system.HealthCheck.Database;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The health check tells a database that takes writes, one that only answers reads, one that is gone and one that hangs. */
class HealthCheckTest {

    @Test
    void aDatabaseThatRefusesWritesIsReadOnly() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(1);
        var health = new HealthCheck(jdbc);
        assertThat(health.database()).isEqualTo(Database.OK);

        // What PostgreSQL really answers: PostgresDatabaseTimeoutsTest.
        when(jdbc.update(anyString())).thenThrow(new UncategorizedSQLException("update", "UPDATE", new SQLException("read-only", "25006")));
        assertThat(health.databaseUp()).isTrue();
        assertThat(health.database()).isEqualTo(Database.READ_ONLY);
    }

    @Test
    void aDatabaseThatIsGoneDoesNotAnswer() {
        var health = new HealthCheck(new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:health-gone;IFEXISTS=TRUE")));
        assertThat(health.databaseUp()).isFalse();
        assertThat(health.database()).isEqualTo(Database.NO_ANSWER);
    }

    @Test
    void aDatabaseThatHangsIsGivenUp() {
        var jdbc = mock(JdbcTemplate.class);
        var never = new CountDownLatch(1);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenAnswer(call -> {
            never.await();
            return 1;
        });
        var health = new HealthCheck(jdbc, Duration.ofMillis(50));
        assertThat(health.databaseUp()).isFalse();
        assertThat(health.database()).isEqualTo(Database.NO_ANSWER);
        never.countDown();
    }
}
