package com.javaboard.service.system;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;
import java.util.Optional;

/** The database connections of this server (HikariCP): in use, idle and requests waiting for one. */
@Component
public class DatabasePoolGauge implements StatusGauge {

    /** The pool now: connections in use, its size, and requests waiting for a connection. */
    public record Usage(int active, int max, int waiting) {
    }

    private final DataSource dataSource;

    public DatabasePoolGauge(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** The pool now, read from memory (no query); empty when the data source is not HikariCP or not started. */
    public Optional<Usage> usage() {
        HikariDataSource hikari;
        try {
            hikari = dataSource.unwrap(HikariDataSource.class);
        } catch (Exception notHikari) {
            return Optional.empty();
        }
        var pool = hikari.getHikariPoolMXBean();
        if (pool == null) {
            return Optional.empty();
        }
        return Optional.of(new Usage(pool.getActiveConnections(), hikari.getMaximumPoolSize(),
                pool.getThreadsAwaitingConnection()));
    }

    @Override
    public List<Reading> readings() {
        return usage().map(usage -> List.of(new Reading("DB 연결",
                usage.active() + " / " + usage.max() + " 사용 중, 대기 " + usage.waiting(),
                "요청이 자주 기다리면 느린 쿼리부터 보고, DB CPU가 남으면 JAVABOARD_DB_POOL_SIZE를 늘립니다",
                usage.waiting() > 0))).orElse(List.of());
    }
}
