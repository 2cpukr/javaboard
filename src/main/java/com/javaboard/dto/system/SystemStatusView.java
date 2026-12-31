package com.javaboard.dto.system;

import com.javaboard.service.system.StatusGauge;

import java.util.List;

/**
 * The system status screen: what this server keeps in memory to write later, its scheduled jobs and how busy it is.
 * Times are shown in the service time zone; numbers count since the server started.
 *
 * @param version   the javaboard version that is running
 * @param server    this server's host name
 * @param startedAt when javaboard started on it
 * @param database  the database server, which starts and stops on its own
 */
public record SystemStatusView(String version, String server, String startedAt, Database database, List<Queue> queues,
                               List<Job> jobs, List<StatusGauge.Reading> readings) {

    /**
     * @param startedAt when it started, or "-" when it cannot be asked
     */
    public record Database(String name, String version, String startedAt) {
    }

    /**
     * @param failing the last write failed and none went through since
     */
    public record Queue(String label, long pending, long written, long dropped, String lastWrite, String lastFailure,
                        String lastError, boolean failing) {
    }

    /**
     * @param name     the method, for developers ({@code Class.method})
     * @param schedule how often it runs
     * @param state    the outcome of its last run: 실행 전, 실행 중, 성공, 실패
     * @param lastRun  when the last run started, or "-"
     * @param nextRun  when it runs next, or "-"
     * @param error    the error of a failed last run
     */
    public record Job(String label, String name, String schedule, String state, String lastRun, String nextRun,
                      String error, boolean failed) {
    }
}
