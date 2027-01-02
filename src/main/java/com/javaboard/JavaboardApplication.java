package com.javaboard;

import com.javaboard.config.DatabaseSettings;
import com.javaboard.config.PreparedStart;
import com.javaboard.config.SharedEntityScan;
import com.javaboard.initializer.admin.FirstAdminCommand;
import com.javaboard.initializer.admin.NoPort;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class JavaboardApplication {

    public static void main(String[] args) {
        useIpv4Stack();
        PreparedStart.useIfPresent();
        if (FirstAdminCommand.requested(args)) {
            var context = firstAdmin().run(args);
            System.exit(SpringApplication.exit(context, context.getBean(FirstAdminCommand.class)));
        }
        application().run(args);
    }

    /** The site, which does not start without a database set ({@link DatabaseSettings}). */
    public static SpringApplication application() {
        var app = new SpringApplication(JavaboardApplication.class);
        app.addInitializers(new DatabaseSettings(), new SharedEntityScan.AtTheBuild());
        app.setDefaultProperties(PreparedStart.buildSettings());
        return app;
    }

    /** {@code --create-admin}: migrate, ask for the first super administrator, and exit; opens no port ({@link NoPort}). */
    public static SpringApplication firstAdmin() {
        var app = application();
        app.addInitializers(new NoPort());
        // Only the questions on the terminal: what a starting site reports hid them. Errors are still printed.
        app.setDefaultProperties(java.util.Map.of("spring.main.banner-mode", "off", "logging.level.root", "ERROR"));
        return app;
    }

    /**
     * Uses IPv4 sockets only, so the server accepts IPv4 connections and audit logs record client IPs
     * as IPv4 (e.g. 127.0.0.1 instead of 0:0:0:0:0:0:0:1). Must run before any socket is created.
     * An explicit {@code -Djava.net.preferIPv4Stack=false} on the command line still takes precedence.
     */
    static void useIpv4Stack() {
        if (System.getProperty("java.net.preferIPv4Stack") == null) {
            System.setProperty("java.net.preferIPv4Stack", "true");
        }
    }
}
