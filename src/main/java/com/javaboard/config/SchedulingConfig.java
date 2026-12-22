package com.javaboard.config;

import com.javaboard.service.system.DatabaseWatch;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** Runs {@code @Scheduled} jobs, on the threads of {@code spring.task.scheduling.pool.size} unless a job names others. */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    /** The one thread of {@link DatabaseWatch}: when the database stops, the shared threads all wait for it. */
    public static final String DATABASE_WATCH = "databaseWatchScheduler";

    /** Not a default candidate, so Spring Boot still makes the shared scheduler. */
    @Bean(name = DATABASE_WATCH, defaultCandidate = false)
    public ThreadPoolTaskScheduler databaseWatchScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("database-watch-");
        scheduler.setDaemon(true);
        return scheduler;
    }
}
