package com.javaboard.db;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.util.UUID;

/**
 * The throwaway schema of a test on a real PostgreSQL ({@code JAVABOARD_PG_TEST_URL}, {@code _USERNAME},
 * {@code _PASSWORD}): the data source, Flyway and Hibernate all work in it, so existing tables are never touched.
 */
final class PostgresTestSchema {

    private PostgresTestSchema() {
    }

    /**
     * A new name per run, so an interrupted earlier run or a parallel one can never be mistaken for this one. Always
     * {@code javaboard_migration_test_*}: the only schema {@code support/TestDatabaseGuard} lets a test use on a real
     * database. One left behind by an interrupted run can be dropped by hand.
     */
    static String name() {
        return "javaboard_migration_test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    static void register(DynamicPropertyRegistry registry, String schema) {
        String url = System.getenv("JAVABOARD_PG_TEST_URL");
        registry.add("spring.datasource.url", () -> url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema);
        registry.add("spring.datasource.username", () -> System.getenv("JAVABOARD_PG_TEST_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("JAVABOARD_PG_TEST_PASSWORD", ""));
        registry.add("spring.flyway.default-schema", () -> schema);
        registry.add("spring.flyway.schemas", () -> schema);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> schema);
    }

    static void drop(JdbcTemplate jdbc, String schema) {
        jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
    }
}
