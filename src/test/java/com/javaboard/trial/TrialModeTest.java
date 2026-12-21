package com.javaboard.trial;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/** The trial only for a jar run with no database settings, no .env and not the prod profile. */
class TrialModeTest {

    private static Properties jar() {
        Properties system = new Properties();
        system.setProperty("java.class.path", "/home/me/javaboard.jar");
        return system;
    }

    @Test
    void aBareJarRunIsTheTrial() {
        assertThat(TrialMode.applies(new String[0], Map.of(), jar(), false)).isTrue();
        assertThat(TrialMode.applies(new String[] {"--spring.profiles.active=dev"}, Map.of(), jar(), false)).isTrue();
    }

    @Test
    void neverWithDatabaseSettingsAnEnvFileOrTheProdProfile() {
        assertThat(TrialMode.applies(new String[0], Map.of("SPRING_DATASOURCE_URL", "jdbc:postgresql://db/app"),
                jar(), false)).isFalse();
        assertThat(TrialMode.applies(new String[] {"--spring.datasource.url=jdbc:postgresql://db/app"}, Map.of(),
                jar(), false)).isFalse();
        Properties system = jar();
        system.setProperty("spring.datasource.url", "jdbc:postgresql://db/app");
        assertThat(TrialMode.applies(new String[0], Map.of(), system, false)).isFalse();
        assertThat(TrialMode.applies(new String[0], Map.of(), jar(), true)).isFalse();
        assertThat(TrialMode.applies(new String[0], Map.of("SPRING_PROFILES_ACTIVE", "prod"), jar(), false)).isFalse();
        assertThat(TrialMode.applies(new String[] {"--spring.profiles.active=x, prod"}, Map.of(), jar(), false))
                .isFalse();
    }

    @Test
    void neverOutsideAJar() {
        Properties classes = new Properties();
        classes.setProperty("java.class.path", "build/classes/java/main" + File.pathSeparator + "lib/a.jar");
        assertThat(TrialMode.applies(new String[0], Map.of(), classes, false)).isFalse();
    }

    @Test
    void anH2FileInPostgreSqlModeOpenToThisComputerOnly() {
        assertThat(TrialMode.properties()).containsEntry(TrialMode.PROPERTY, "true")
                .containsEntry("server.address", "127.0.0.1")
                .hasEntrySatisfying("spring.datasource.url", url -> assertThat(url)
                        .startsWith("jdbc:h2:file:./javaboard-trial;MODE=PostgreSQL"));
    }
}
