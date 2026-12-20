package com.javaboard.support;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Stops a test context before any bean is made when its database is not the in-memory H2 one. Tests build their
 * schema with Hibernate {@code create-drop}, so a {@code SPRING_DATASOURCE_URL} left in the environment (for example
 * after sourcing {@code .env}) would otherwise point them at a real database and drop its tables. The only exception
 * is {@code com.javaboard.db.PostgresFlywayMigrationTest}, which works in its own throwaway
 * {@code javaboard_migration_test_*} schema. Registered for every test context in {@code META-INF/spring.factories}.
 */
public class TestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    static final String THROWAWAY_SCHEMA = "currentSchema=javaboard_migration_test_";

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        // Checked once every property source (including @DynamicPropertySource) is in place, before beans exist.
        context.addBeanFactoryPostProcessor(beanFactory -> check(context.getEnvironment().getProperty("spring.datasource.url")));
    }

    static void check(String url) {
        if (url == null || url.startsWith("jdbc:h2:mem:") || url.contains(THROWAWAY_SCHEMA)) {
            return;
        }
        throw new IllegalStateException("Tests must not use a real database (they drop and create tables), but "
                + "spring.datasource.url points at one. Unset SPRING_DATASOURCE_* (e.g. a sourced .env) and run again; "
                + "only PostgresFlywayMigrationTest may use PostgreSQL, through JAVABOARD_PG_TEST_*.");
    }
}
