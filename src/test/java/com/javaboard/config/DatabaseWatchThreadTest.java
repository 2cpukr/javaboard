package com.javaboard.config;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import static org.assertj.core.api.Assertions.assertThat;

/** The database watch has a thread of its own, and the other scheduled jobs keep the shared ones. */
class DatabaseWatchThreadTest extends WebIntegrationTest {

    @Autowired
    @Qualifier(SchedulingConfig.DATABASE_WATCH)
    private ThreadPoolTaskScheduler watch;
    @Autowired
    @Qualifier("taskScheduler")
    private ThreadPoolTaskScheduler shared;

    @Test
    void theWatchDoesNotShareTheThreadsOfTheOtherJobs() {
        assertThat(shared).isNotSameAs(watch);
        assertThat(shared.getScheduledThreadPoolExecutor().getCorePoolSize()).isEqualTo(4);
        assertThat(shared.getScheduledThreadPoolExecutor().getQueue().size()).isGreaterThan(10);
        // Only DatabaseWatch: waiting for its next turn, or running.
        assertThat(watch.getScheduledThreadPoolExecutor().getQueue().size()).isLessThanOrEqualTo(1);
        assertThat(watch.getScheduledThreadPoolExecutor().getTaskCount()).isGreaterThanOrEqualTo(1);
    }
}
