package com.javaboard.service.system;

import com.javaboard.config.SpareConnections;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;
import java.util.Optional;

/** The database connections of this server (HikariCP): in use, idle and requests waiting for one. */
@Component
public class DatabasePoolGauge implements StatusGauge {

    /**
     * The pool now: connections in use, its size, how many of them are kept for requests that have one already
     * ({@link SpareConnections}), and requests waiting for a connection.
     */
    public record Usage(int active, int max, int spare, int waiting) {

        /** Whether the connections that requests without one share are all in use, so that the next one waits. */
        public boolean full() {
            return active >= max - spare;
        }
    }

    private final DataSource dataSource;

    public DatabasePoolGauge(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** The pool now, read from memory (no query); empty when the data source is not HikariCP or not started. */
    public Optional<Usage> usage() {
        HikariDataSource hikari;
        SpareConnections.InTurn turns;
        try {
            hikari = dataSource.unwrap(HikariDataSource.class);
            turns = dataSource.unwrap(SpareConnections.InTurn.class);
        } catch (Exception notHikari) {
            return Optional.empty();
        }
        var pool = hikari.getHikariPoolMXBean();
        if (pool == null) {
            return Optional.empty();
        }
        return Optional.of(new Usage(pool.getActiveConnections(), hikari.getMaximumPoolSize(), turns.spare(),
                turns.waiting() + pool.getThreadsAwaitingConnection()));
    }

    @Override
    public List<Reading> readings() {
        return usage().map(usage -> List.of(new Reading("DB 연결",
                usage.active() + " / " + usage.max() + " 사용 중, 대기 " + usage.waiting(),
                (usage.spare() > 0 ? usage.spare() + "개는 연결을 이미 쓰는 요청의 몫으로 남겨 둡니다. " : "")
                        + "요청이 자주 기다리면 느린 쿼리부터 보고, DB CPU가 남으면 JAVABOARD_DB_POOL_SIZE를 늘립니다",
                usage.waiting() > 0))).orElse(List.of());
    }
}
