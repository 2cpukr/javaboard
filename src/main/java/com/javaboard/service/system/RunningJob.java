package com.javaboard.service.system;

import java.util.Optional;

/**
 * The scheduled job the current thread is running, by its {@link JobLabel} ({@link ScheduledJobWatch} sets and clears
 * it around each run), so records written during the run can say where they came from (the slow query records).
 */
public final class RunningJob {

    private record Job(String label, Class<?> type) {
    }

    private static final ThreadLocal<Job> JOB = new ThreadLocal<>();

    private RunningJob() {
    }

    /** The label of the job this thread is running; empty on any other thread (a request, start-up). */
    public static Optional<String> label() {
        return Optional.ofNullable(JOB.get()).map(Job::label);
    }

    /** The class of that job. */
    public static Optional<Class<?>> type() {
        return Optional.ofNullable(JOB.get()).map(Job::type);
    }

    static void set(String label, Class<?> type) {
        JOB.set(new Job(label, type));
    }

    static void clear() {
        JOB.remove();
    }
}
