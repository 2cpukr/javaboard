package com.javaboard.service.system;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Whether this server can answer: the database replies to the smallest query. For outside watchers ({@code /healthz}). */
@Component
public class HealthCheck {

    private final JdbcTemplate jdbc;

    public HealthCheck(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean databaseUp() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
