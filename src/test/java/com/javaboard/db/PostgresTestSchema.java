package com.javaboard.db;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.sql.DriverManager;
import java.sql.SQLException;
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
        register(registry, schema, schema);
    }

    /** @param searchPath where names are looked for: with {@code public} for what uses an extension's own operators */
    static void register(DynamicPropertyRegistry registry, String schema, String searchPath) {
        String url = System.getenv("JAVABOARD_PG_TEST_URL");
        sharedExtension(url);
        registry.add("spring.datasource.url", () -> url + (url.contains("?") ? "&" : "?") + "currentSchema=" + searchPath);
        registry.add("spring.datasource.username", () -> System.getenv("JAVABOARD_PG_TEST_USERNAME"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("JAVABOARD_PG_TEST_PASSWORD", ""));
        registry.add("spring.flyway.default-schema", () -> schema);
        registry.add("spring.flyway.schemas", () -> schema);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> schema);
    }

    /**
     * pg_trgm goes into {@code public} before any migration runs. Otherwise V35 creates it in the schema of the test
     * that runs first, and dropping that schema takes the extension and the search indexes of the tests still running
     * (their searches then fail or deadlock with the drop). The advisory lock keeps two test processes from creating
     * it at once.
     */
    private static void sharedExtension(String url) {
        try (var connection = DriverManager.getConnection(url, System.getenv("JAVABOARD_PG_TEST_USERNAME"),
                System.getenv().getOrDefault("JAVABOARD_PG_TEST_PASSWORD", ""));
             var statement = connection.createStatement()) {
            statement.execute("SELECT pg_advisory_lock(7235001)");
            statement.execute("CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public");
            // The same for pgvector (V198) where the server has it.
            statement.execute("DO $$ BEGIN IF EXISTS (SELECT 1 FROM pg_available_extensions WHERE name = 'vector') THEN "
                    + "CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA public; END IF; END $$");
        } catch (SQLException failed) {
            throw new IllegalStateException("pg_trgm could not be created in the test database", failed);
        }
    }

    static void drop(JdbcTemplate jdbc, String schema) {
        jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
    }
}
