package com.javaboard.service.system;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;

/** The database connections of this server (HikariCP): in use, idle and requests waiting for one. */
@Component
public class DatabasePoolGauge implements StatusGauge {

    private final DataSource dataSource;

    public DatabasePoolGauge(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<Reading> readings() {
        HikariDataSource hikari;
        try {
            hikari = dataSource.unwrap(HikariDataSource.class);
        } catch (Exception notHikari) {
            return List.of();
        }
        var pool = hikari.getHikariPoolMXBean();
        if (pool == null) {
            return List.of();
        }
        int max = hikari.getMaximumPoolSize();
        int active = pool.getActiveConnections();
        int waiting = pool.getThreadsAwaitingConnection();
        return List.of(new Reading("DB 연결", active + " / " + max + " 사용 중, 대기 " + waiting,
                "요청이 자주 기다리면 느린 쿼리부터 보고, DB CPU가 남으면 JAVABOARD_DB_POOL_SIZE를 늘립니다",
                waiting > 0));
    }
}
