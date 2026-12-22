package com.javaboard.service.system;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Whether this server's database answers, for outside watchers ({@code /healthz}) and {@link DatabaseWatch}. Asked off
 * the caller's thread and given up after {@link #LIMIT}, so a database that hangs is told like one that is gone.
 */
@Component
public class HealthCheck {

    /** What the database does: takes reads and writes, reads only, or nothing. */
    public enum Database {
        OK, READ_ONLY, NO_ANSWER
    }

    /** Longer than the wait for a connection (spring.datasource.hikari.connection-timeout, 5 seconds). */
    static final Duration LIMIT = Duration.ofSeconds(8);

    private final JdbcTemplate jdbc;
    private final Duration limit;

    @Autowired
    public HealthCheck(JdbcTemplate jdbc) {
        this(jdbc, LIMIT);
    }

    HealthCheck(JdbcTemplate jdbc, Duration limit) {
        this.jdbc = jdbc;
        this.limit = limit;
    }

    /** Whether the database replies to the smallest query. */
    public boolean databaseUp() {
        return within(this::answers, false);
    }

    /** Whether it also takes writes: an UPDATE of no row, which a read-only database refuses and which changes nothing. */
    public Database database() {
        return within(() -> {
            if (!answers()) {
                return Database.NO_ANSWER;
            }
            try {
                jdbc.update("UPDATE site_settings SET setting_value = setting_value WHERE 1 = 0");
                return Database.OK;
            } catch (RuntimeException e) {
                return answers() ? Database.READ_ONLY : Database.NO_ANSWER;
            }
        }, Database.NO_ANSWER);
    }

    private boolean answers() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private <T> T within(Supplier<T> question, T otherwise) {
        var answer = new FutureTask<>(question::get);
        Thread.ofVirtual().name("database-check").start(answer);
        try {
            return answer.get(limit.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return otherwise;
        } catch (Exception e) {
            return otherwise;
        }
    }
}
