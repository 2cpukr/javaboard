package com.javaboard.service.system;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What only a real PostgreSQL answers is in {@code db/PostgresFeaturesTest}. */
class DatabaseServerTest {

    @Test
    void theVersionGoesWithoutThePackagesOwn() {
        assertThat(DatabaseServer.plainVersion("19.0 (Ubuntu 19.0-1.pgdg26.04+1)")).isEqualTo("19.0");
        assertThat(DatabaseServer.plainVersion("19.0")).isEqualTo("19.0");
    }
}
