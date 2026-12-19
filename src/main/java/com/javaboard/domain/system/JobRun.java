package com.javaboard.domain.system;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** One run of a scheduled job on a calendar and how it ended (V80 {@code job_runs}). */
@Entity
@Table(name = "job_runs")
public class JobRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_key", nullable = false, updatable = false, length = AdminAlert.MAX_KEY)
    private String jobKey;

    @Column(name = "job_label", nullable = false, updatable = false, length = AdminAlert.MAX_TITLE)
    private String jobLabel;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at", nullable = false, updatable = false)
    private Instant finishedAt;

    @Column(name = "success", nullable = false, updatable = false)
    private boolean success;

    @Column(name = "message", updatable = false, length = AdminAlert.MAX_MESSAGE)
    private String message;

    protected JobRun() {
    }

    public JobRun(String jobKey, String jobLabel, Instant startedAt, Instant finishedAt, boolean success, String message) {
        this.jobKey = AdminAlert.cut(jobKey, AdminAlert.MAX_KEY);
        this.jobLabel = AdminAlert.cut(jobLabel, AdminAlert.MAX_TITLE);
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.success = success;
        this.message = AdminAlert.cut(message, AdminAlert.MAX_MESSAGE);
    }

    public Long getId() {
        return id;
    }

    public String getJobKey() {
        return jobKey;
    }

    public String getJobLabel() {
        return jobLabel;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }
}
