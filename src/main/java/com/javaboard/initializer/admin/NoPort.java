package com.javaboard.initializer.admin;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Opens no port for {@code --create-admin}, so it runs beside a running site. Port -1 keeps the web application (its
 * beans need it). First of all settings: as a default property it lost to the site's own {@code SERVER_PORT} in .env,
 * and the command stopped because the running site had that port.
 */
public class NoPort implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        context.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("noPort", Map.of("server.port", "-1")));
    }
}
