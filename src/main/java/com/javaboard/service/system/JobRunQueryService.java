package com.javaboard.service.system;

import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.system.AdminAlertRepository;
import com.javaboard.repository.system.JobRunRepository;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The results of scheduled jobs for administrators (menu {@value #MENU}): every run of the jobs on a calendar
 * ({@code job_runs}, success or failure with its message), only the failed ones, or the jobs that did not run when due
 * (the {@link AdminAlerts#JOB_MISSED} alerts, with how many times and whether an administrator confirmed them).
 */
@Service
public class JobRunQueryService {

    public static final String MENU = "job-runs";

    /** One run: the job, when it started, how long it took, whether it worked, and its message. */
    public record Run(String job, String startedAt, String took, boolean success, String message) {
    }

    /** A job that did not run when due: what was said, how many times, the last time and whether confirmed. */
    public record Missed(String title, String message, int occurrences, String lastAt, boolean confirmed) {
    }

    private final JobRunRepository runs;
    private final AdminAlertRepository alerts;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;

    public JobRunQueryService(JobRunRepository runs, AdminAlertRepository alerts, DisplayTime displayTime,
                              AdminListSettings listSettings) {
        this.runs = runs;
        this.alerts = alerts;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
    }

    /** One page (1-based) of runs, newest first; only failures when {@code failedOnly}. */
    @Transactional(readOnly = true)
    public Page<Run> runs(boolean failedOnly, int page) {
        var request = request(page);
        var found = failedOnly ? runs.findBySuccessFalseOrderByStartedAtDescIdDesc(request)
                : runs.findByOrderByStartedAtDescIdDesc(request);
        return found.map(run -> new Run(run.getJobLabel(), displayTime.format(run.getStartedAt()),
                took(run.getFinishedAt().toEpochMilli() - run.getStartedAt().toEpochMilli()), run.isSuccess(),
                run.getMessage()));
    }

    /** One page (1-based) of the jobs that did not run when due, the latest first. */
    @Transactional(readOnly = true)
    public Page<Missed> missed(int page) {
        return alerts.findByKindOrderByLastAtDesc(AdminAlerts.JOB_MISSED, request(page)).map(alert -> new Missed(
                alert.getTitle(), alert.getMessage(), alert.getOccurrences(), displayTime.format(alert.getLastAt()),
                alert.getConfirmedAt() != null));
    }

    private PageRequest request(int page) {
        return PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
    }

    /** "0.4초", "12초", "3분 5초". */
    static String took(long millis) {
        if (millis < 10_000) {
            return String.format("%.1f초", Math.max(millis, 0) / 1000.0);
        }
        long seconds = millis / 1000;
        return seconds < 60 ? seconds + "초" : seconds / 60 + "분 " + seconds % 60 + "초";
    }
}
