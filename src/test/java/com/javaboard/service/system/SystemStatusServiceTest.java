package com.javaboard.service.system;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SystemStatusServiceTest {

    @Test
    void theDatabaseVersionGoesWithoutThePackagesOwn() {
        assertThat(SystemStatusService.databaseName("PostgreSQL", "19.0 (Ubuntu 19.0-1.pgdg26.04+1)")).isEqualTo("PostgreSQL 19.0");
        assertThat(SystemStatusService.databaseName("PostgreSQL", "19.0")).isEqualTo("PostgreSQL 19.0");
    }
}
