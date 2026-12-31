package com.javaboard.service.system;

import com.javaboard.dto.system.SystemStatusView;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.IntervalTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.config.Task;
import org.springframework.scheduling.config.TaskExecutionOutcome;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.ScheduledMethodRunnable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ClassUtils;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Gathers the system status screen from this server's memory: every {@link MemoryQueue}, every {@code @Scheduled}
 * method (Spring keeps when each last ran, how it ended and when it runs next; {@link JobLabel} names it) and every
 * {@link StatusGauge}. A new queue, job or gauge shows up by itself. Nothing is stored; with several servers each shows
 * its own.
 */
@Service
public class SystemStatusService {

    public static final String MENU = "system-status";
    /** The scheduled jobs with how each last run ended. */
    static final String JOBS_PATH = "/admin/system-status#scheduled-jobs";

    private final List<MemoryQueue> queues;
    private final List<StatusGauge> gauges;
    private final ObjectProvider<ScheduledTaskHolder> schedules;
    private final DisplayTime displayTime;
    private final JdbcTemplate jdbc;

    public SystemStatusService(List<MemoryQueue> queues, List<StatusGauge> gauges,
                               ObjectProvider<ScheduledTaskHolder> schedules, DisplayTime displayTime,
                               JdbcTemplate jdbc) {
        this.queues = queues;
        this.gauges = gauges;
        this.schedules = schedules;
        this.displayTime = displayTime;
        this.jdbc = jdbc;
    }

    /** Read-only, for the cached settings some gauges read. */
    @Transactional(readOnly = true)
    public SystemStatusView status() {
        var queueRows = queues.stream().map(MemoryQueue::queueStatus).map(this::queue)
                .sorted(Comparator.comparing(SystemStatusView.Queue::label)).toList();
        var jobRows = schedules.orderedStream().flatMap(holder -> holder.getScheduledTasks().stream()).map(this::job)
                .sorted(Comparator.comparing(SystemStatusView.Job::label)).toList();
        var readings = gauges.stream().flatMap(gauge -> gauge.readings().stream()).toList();
        return new SystemStatusView(JavaboardVersion.current(), database(), hostName(),
                time(Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime())),
                queueRows, jobRows, readings);
    }

    private SystemStatusView.Queue queue(QueueStatus status) {
        boolean failing = status.lastFailure() != null
                && (status.lastWrite() == null || status.lastFailure().isAfter(status.lastWrite()));
        return new SystemStatusView.Queue(status.label(), status.pending(), status.written(), status.dropped(),
                time(status.lastWrite()), time(status.lastFailure()), status.lastError(), failing);
    }

    private SystemStatusView.Job job(ScheduledTask scheduled) {
        var task = scheduled.getTask();
        var method = method(task.getRunnable());
        var name = method.map(found -> found.getDeclaringClass().getSimpleName() + "." + found.getName())
                .orElse(task.getRunnable().toString());
        var label = method.map(found -> found.getAnnotation(JobLabel.class)).map(JobLabel::value).orElse(name);
        var outcome = task.getLastExecutionOutcome();
        var status = outcome == null ? TaskExecutionOutcome.Status.NONE : outcome.status();
        var error = status == TaskExecutionOutcome.Status.ERROR && outcome.throwable() != null
                ? outcome.throwable().toString() : null;
        return new SystemStatusView.Job(label, name, schedule(task), state(status),
                time(outcome == null ? null : outcome.executionTime()), time(scheduled.nextExecution()), error,
                status == TaskExecutionOutcome.Status.ERROR);
    }

    /**
     * The scheduled method. Spring wraps it to keep the outcome, and the wrapper names it only in {@code toString()}
     * ({@code package.Class.method}), so it is found again by that name.
     */
    static Optional<Method> method(Runnable runnable) {
        if (runnable instanceof ScheduledMethodRunnable scheduled) {
            return Optional.of(scheduled.getMethod());
        }
        var text = runnable.toString();
        int dot = text.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        try {
            var type = ClassUtils.forName(text.substring(0, dot), SystemStatusService.class.getClassLoader());
            var name = text.substring(dot + 1);
            return Arrays.stream(type.getDeclaredMethods())
                    .filter(found -> found.getName().equals(name) && found.isAnnotationPresent(Scheduled.class)).findFirst();
        } catch (ClassNotFoundException | LinkageError notAMethod) {
            return Optional.empty();
        }
    }

    private static String state(TaskExecutionOutcome.Status status) {
        return switch (status) {
            case NONE -> "실행 전";
            case STARTED -> "실행 중";
            case SUCCESS -> "성공";
            case ERROR -> "실패";
        };
    }

    /** "10초마다", "6시간마다", or the cron expression. */
    static String schedule(Task task) {
        if (task instanceof IntervalTask interval) {
            return every(interval.getIntervalDuration());
        }
        if (task instanceof CronTask cron) {
            return "cron " + cron.getExpression();
        }
        return "-";
    }

    static String every(Duration duration) {
        long seconds = duration.toSeconds();
        if (seconds > 0 && seconds % 3600 == 0) {
            return seconds / 3600 + "시간마다";
        }
        if (seconds > 0 && seconds % 60 == 0) {
            return seconds / 60 + "분마다";
        }
        if (seconds > 0) {
            return seconds + "초마다";
        }
        return duration.toMillis() + "ms마다";
    }

    private String time(Instant instant) {
        return instant == null ? "-" : displayTime.format(instant);
    }

    /** The driver was told the version as it connected, so this asks the database nothing. */
    private String database() {
        return jdbc.execute((ConnectionCallback<String>) connection -> {
            var server = connection.getMetaData();
            return databaseName(server.getDatabaseProductName(), server.getDatabaseProductVersion());
        });
    }

    /** Without the package's own version that Ubuntu adds: "19.0 (Ubuntu 19.0-1.pgdg26.04+1)" is 19.0. */
    static String databaseName(String product, String version) {
        return product + " " + version.split(" ", 2)[0];
    }

    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception unknown) {
            return "-";
        }
    }
}
