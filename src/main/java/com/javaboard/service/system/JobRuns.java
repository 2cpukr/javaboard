package com.javaboard.service.system;

import com.javaboard.domain.system.JobRun;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.system.JobRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * The run record of scheduled jobs on a calendar (V80 {@code job_runs}), written by {@link ScheduledJobWatch} in its
 * own transaction; writing never throws, so it cannot stop the job.
 */
@Service
public class JobRuns {

    static final int SHOWN = 50;
    private static final Logger log = LoggerFactory.getLogger(JobRuns.class);

    private final JobRunRepository runs;
    private final NewTransaction transaction;

    public JobRuns(JobRunRepository runs, NewTransaction transaction) {
        this.runs = runs;
        this.transaction = transaction;
    }

    public void record(String jobKey, String jobLabel, Instant startedAt, Instant finishedAt, boolean success,
                       String message) {
        try {
            transaction.run(() -> runs.save(new JobRun(jobKey, jobLabel, startedAt, finishedAt, success, message)));
        } catch (RuntimeException e) {
            log.error("Run of {} not recorded: {}", jobKey, e.getMessage());
        }
    }

    /** The latest {@value #SHOWN} runs, newest first. */
    @Transactional(readOnly = true)
    public List<JobRun> latest() {
        return runs.findAllByOrderByStartedAtDescIdDesc(PageRequest.of(0, SHOWN));
    }
}
