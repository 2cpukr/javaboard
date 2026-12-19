package com.javaboard.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A test context refuses any database but in-memory H2 and the PostgreSQL migration test's throwaway schema. */
class TestDatabaseGuardTest {

    @Test
    void onlyH2AndTheThrowawayMigrationSchemaAreAllowed() {
        assertThatCode(() -> TestDatabaseGuard.check("jdbc:h2:mem:test-1")).doesNotThrowAnyException();
        assertThatCode(() -> TestDatabaseGuard.check("jdbc:postgresql://127.0.0.1:5432/app_db?currentSchema="
                + "javaboard_migration_test_0123456789ab")).doesNotThrowAnyException();
        assertThatThrownBy(() -> TestDatabaseGuard.check("jdbc:postgresql://127.0.0.1:5432/app_db"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("must not use a real database");
        assertThatThrownBy(() -> TestDatabaseGuard.check("jdbc:mariadb://db/app_db"))
                .isInstanceOf(IllegalStateException.class);
        // A file database keeps tables that the tests would drop (design review 02, R01).
        assertThatThrownBy(() -> TestDatabaseGuard.check("jdbc:h2:file:/var/lib/javaboard/data"))
                .isInstanceOf(IllegalStateException.class);
    }
}
