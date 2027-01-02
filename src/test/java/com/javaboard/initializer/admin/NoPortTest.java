package com.javaboard.initializer.admin;

import com.javaboard.JavaboardApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code --create-admin} beside a running site: the site's SERVER_PORT in .env does not make it open that port. */
class NoPortTest {

    @Test
    void theCommandOpensNoPortWhateverTheSiteSets() {
        assertThat(port(JavaboardApplication.firstAdmin())).isEqualTo(-1);
        assertThat(port(JavaboardApplication.application())).as("the site itself").isEqualTo(8123);
    }

    /** The port this application would start with when .env has SERVER_PORT=8123. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Integer port(SpringApplication app) {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new SystemEnvironmentPropertySource("env",
                    Map.of("SERVER_PORT", "8123", "SPRING_DATASOURCE_URL", "jdbc:postgresql://db/app")));
            for (ApplicationContextInitializer initializer : app.getInitializers()) {
                initializer.initialize((ConfigurableApplicationContext) context);
            }
            return context.getEnvironment().getProperty("server.port", Integer.class);
        }
    }
}
