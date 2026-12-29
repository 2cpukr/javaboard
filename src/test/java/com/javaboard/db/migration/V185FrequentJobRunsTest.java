package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V185 deletes only the successes of the three jobs that run every minute: failures and other jobs' runs stay. */
class V185FrequentJobRunsTest {

    @Test
    void onlyTheSuccessesOfTheEveryMinuteJobsGo() {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v185-job-runs;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("183").load().migrate();
        for (var job : new String[]{"PolicyScheduleJob.promoteDue", "PollCloseNotices.noticeClosed", "GiveawayDraw.drawDue",
                "LogRetention.removeExpired"}) {
            for (var success : new boolean[]{true, false}) {
                jdbc.update("INSERT INTO job_runs (job_key, job_label, started_at, finished_at, success) VALUES (?, ?, "
                        + "TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:01', ?)", job, job, success);
            }
        }
        flyway.target("185").load().migrate();
        assertThat(jdbc.queryForList("SELECT job_key FROM job_runs WHERE success = TRUE", String.class))
                .containsExactly("LogRetention.removeExpired");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM job_runs WHERE success = FALSE", Integer.class)).isEqualTo(4);
    }
}
