package com.javaboard.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.time.Duration;
import java.util.Optional;

/**
 * How long the database may work on one statement and wait for one lock, set on every connection of the pool
 * ({@code javaboard.db.statement-timeout}, 30 seconds; {@code javaboard.db.lock-timeout}, 10 seconds; 0 = no limit).
 * PostgreSQL itself has no limit by default, so one slow search or one statement waiting behind a lock would hold its
 * connection until it ends, and a few of them use up the pool and stop every page. With the limits the database
 * cancels that statement: its request fails (recorded in the error records) and the connection is free again.
 * <p>
 * Only PostgreSQL is set here (its {@code SET} runs when a connection opens, nothing is stored in the database); on
 * another database set its own limits on the server. Migrations are not limited: Flyway turns both off on its own
 * connection, since one migration may rightly take minutes on a large table (INSTALL 10.1).
 */
@Configuration(proxyBeanMethods = false)
public class DatabaseTimeouts {

    static final String STATEMENT_KEY = "javaboard.db.statement-timeout";
    static final String LOCK_KEY = "javaboard.db.lock-timeout";
    private static final String POSTGRESQL = "jdbc:postgresql:";
    private static final String NO_LIMITS = "SET statement_timeout = 0; SET lock_timeout = 0";

    /** Static and reading the environment itself: it must exist before the data source and every other bean. */
    @Bean
    static BeanPostProcessor databaseTimeoutsOnThePool(Environment environment) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof HikariDataSource pool) {
                    apply(pool, environment.getProperty(STATEMENT_KEY, Duration.class, Duration.ZERO),
                            environment.getProperty(LOCK_KEY, Duration.class, Duration.ZERO));
                }
                return bean;
            }
        };
    }

    /** Migrations run without the limits, on PostgreSQL only (the statement is PostgreSQL's). */
    @Bean
    FlywayConfigurationCustomizer migrationsWithoutDatabaseTimeouts(Environment environment) {
        return configuration -> {
            if (isPostgresql(environment.getProperty("spring.datasource.url"))) {
                configuration.initSql(NO_LIMITS);
            }
        };
    }

    /** Sets the pool's connections up with the limits; a pool of another database or with its own set-up is left. */
    static void apply(HikariDataSource pool, Duration statement, Duration lock) {
        if (pool.getConnectionInitSql() == null && isPostgresql(pool.getJdbcUrl())) {
            initSql(statement, lock).ifPresent(pool::setConnectionInitSql);
        }
    }

    /** The statements run on a new connection; empty when neither limit is set. */
    static Optional<String> initSql(Duration statement, Duration lock) {
        if (limited(statement) || limited(lock)) {
            return Optional.of("SET statement_timeout = " + millis(statement) + "; SET lock_timeout = " + millis(lock));
        }
        return Optional.empty();
    }

    private static boolean isPostgresql(String url) {
        return url != null && url.startsWith(POSTGRESQL);
    }

    private static boolean limited(Duration limit) {
        return limit != null && limit.isPositive();
    }

    private static long millis(Duration limit) {
        return limited(limit) ? limit.toMillis() : 0;
    }
}
