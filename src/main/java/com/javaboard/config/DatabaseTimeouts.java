package com.javaboard.config;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * How long the database may work on one statement and wait for one lock (30 and 10 seconds until the site settings
 * are read, {@code service/system/DatabaseTimeoutSettings}; 0 = no limit). PostgreSQL itself has no limit by default,
 * so one slow search or one statement waiting behind a lock would hold its connection until it ends, and a few of
 * them use up the pool and stop every page. With the limits the database cancels that statement: its request fails
 * (recorded in the error records) and the connection is free again.
 * <p>
 * Only a PostgreSQL pool is limited (the {@code SET} is PostgreSQL's; nothing is stored in the database); on another
 * database set its own limits on the server. A connection handed out by the pool gets the current limits when the
 * ones it was last given differ, so a changed setting applies from the next request without a restart and costs
 * nothing otherwise. Migrations run without limits ({@link #withoutLimits}): one may rightly take minutes on a large
 * table (INSTALL 10.1).
 */
@Component
public class DatabaseTimeouts implements BeanPostProcessor, Ordered {

    /** The limits to give connections; {@code null} or not positive means none. */
    public record Limits(Duration statement, Duration lock) {

        public static final Limits NONE = new Limits(Duration.ZERO, Duration.ZERO);

        /** What a connection runs to take these limits. */
        String sql() {
            return "SET statement_timeout = " + millis(statement) + "; SET lock_timeout = " + millis(lock);
        }

        private static long millis(Duration limit) {
            return limit != null && limit.isPositive() ? limit.toMillis() : 0;
        }
    }

    static final Limits DEFAULT = new Limits(Duration.ofSeconds(30), Duration.ofSeconds(10));
    private static final String POSTGRESQL = "jdbc:postgresql:";

    /** The statement each database connection last ran; a connection the pool closed is forgotten with it. */
    private final Map<Connection, String> given = Collections.synchronizedMap(new WeakHashMap<>());
    private volatile Limits limits = DEFAULT;
    private volatile boolean suspended;

    /** Sets the limits for every connection handed out from now on. */
    public void use(Limits limits) {
        this.limits = limits;
    }

    public Limits limits() {
        return limits;
    }

    /** Runs {@code work} with no limits on the connections it takes (other threads' too, meanwhile: start-up only). */
    public void withoutLimits(Runnable work) {
        suspended = true;
        try {
            work.run();
        } finally {
            suspended = false;
        }
    }

    @Bean
    FlywayMigrationStrategy migrationsWithoutDatabaseTimeouts() {
        return flyway -> withoutLimits(flyway::migrate);
    }

    /** With the other wrappers of the pool, before {@link LateConnections}. */
    @Override
    public int getOrder() {
        return LateConnections.BEFORE;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        var pool = pool(bean);
        return pool != null && limited(pool.getJdbcUrl()) ? new Limited((DataSource) bean) : bean;
    }

    /**
     * The connection pool when {@code bean} is it, or is it wrapped by the other post-processors of this package
     * ({@link StatementWatch}, {@link SpareConnections}; they run in no set order); null for any other bean.
     */
    static HikariDataSource pool(Object bean) {
        var inner = bean;
        while (inner instanceof DelegatingDataSource wrapper) {
            inner = wrapper.getTargetDataSource();
        }
        return inner instanceof HikariDataSource pool ? pool : null;
    }

    static boolean limited(String url) {
        return url != null && url.startsWith(POSTGRESQL);
    }

    /** Gives {@code connection} the current limits unless they are the ones it already has. */
    void prepare(Connection connection) throws SQLException {
        var sql = (suspended ? Limits.NONE : limits).sql();
        var database = connection.unwrap(Connection.class);
        if (!sql.equals(given.get(database))) {
            try (var statement = connection.createStatement()) {
                statement.execute(sql);
            }
            given.put(database, sql);
        }
    }

    /** The pool, handing out connections with the limits; everything else (and {@code unwrap}) is the pool's own. */
    private final class Limited extends DelegatingDataSource {

        Limited(DataSource pool) {
            super(pool);
        }

        @Override
        public Connection getConnection() throws SQLException {
            return prepared(super.getConnection());
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return prepared(super.getConnection(username, password));
        }

        private Connection prepared(Connection connection) throws SQLException {
            try {
                prepare(connection);
                return connection;
            } catch (SQLException | RuntimeException e) {
                connection.close();
                throw e;
            }
        }
    }
}
