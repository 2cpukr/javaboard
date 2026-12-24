package com.javaboard.config.session;

import org.junit.jupiter.api.Test;
import org.springframework.session.config.SessionRepositoryCustomizer;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.session.jdbc.MySqlJdbcIndexedSessionRepositoryCustomizer;
import org.springframework.session.jdbc.PostgreSqlJdbcIndexedSessionRepositoryCustomizer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Two requests may add the same value to a session at the same moment: each database gets Spring Session's own statement
 * for it. What it does on a real PostgreSQL is in {@code db/PostgresFeaturesTest}.
 */
class SessionValuesTest {

    private static SessionRepositoryCustomizer<JdbcIndexedSessionRepository> on(String product) throws Exception {
        var database = mock(DatabaseMetaData.class);
        when(database.getDatabaseProductName()).thenReturn(product);
        var connection = mock(Connection.class);
        when(connection.getMetaData()).thenReturn(database);
        var dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(connection);
        return new LightSessionsAutoConfiguration().valuesAddedTwice(dataSource);
    }

    @Test
    void eachDatabaseKeepsTheLaterValueItsOwnWay() throws Exception {
        assertThat(on("PostgreSQL")).isInstanceOf(PostgreSqlJdbcIndexedSessionRepositoryCustomizer.class);
        assertThat(on("MySQL")).isInstanceOf(MySqlJdbcIndexedSessionRepositoryCustomizer.class);
        assertThat(on("MariaDB")).isInstanceOf(MySqlJdbcIndexedSessionRepositoryCustomizer.class);
    }
}
