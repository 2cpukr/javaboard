package com.javaboard.service.system;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;

/** The database server this site is connected to: its version, and since when it has been running. */
@Component
public class DatabaseServer {

    private static final String POSTGRESQL = "PostgreSQL";

    private final JdbcTemplate jdbc;

    public DatabaseServer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param name      for example "PostgreSQL"
     * @param version   for example "19.0"
     * @param startedAt {@code null} when it cannot be asked (H2 in tests)
     */
    public record Running(String name, String version, Instant startedAt) {
    }

    /** The driver was told the name and version as it connected; only the start is asked for. */
    public Running running() {
        return jdbc.execute((ConnectionCallback<Running>) connection -> {
            var server = connection.getMetaData();
            var name = server.getDatabaseProductName();
            return new Running(name, plainVersion(server.getDatabaseProductVersion()),
                    name.equals(POSTGRESQL) ? startedAt() : null);
        });
    }

    private Instant startedAt() {
        var started = jdbc.queryForObject("SELECT pg_postmaster_start_time()", OffsetDateTime.class);
        return started == null ? null : started.toInstant();
    }

    /** Without the package's own version that Ubuntu adds: "19.0 (Ubuntu 19.0-1.pgdg26.04+1)" is 19.0. */
    static String plainVersion(String version) {
        return version.split(" ", 2)[0];
    }
}
