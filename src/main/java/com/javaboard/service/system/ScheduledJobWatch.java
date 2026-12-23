package com.javaboard.service.system;

import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Watches every {@code @Scheduled} method, so a new scheduled job is watched without code of its own: Spring observes
 * each run of one ({@link ScheduledTaskObservationContext}). A run that ends in an exception raises a
 * {@link AdminAlerts#JOB_FAILED} alert named by the method's {@link JobLabel}
 * (one that failed for want of a database connection is told with the database's trouble, {@link DatabaseWatch}), with the error's place but not its message, which goes to
 * Telegram too; every run of a job on a calendar
 * ({@code cron}) is also written to {@link JobRuns} with how it ended. Runs started otherwise (startup events) are not
 * observed. A job of a module that keeps its own records is told to the module instead ({@link ModuleLogRouter}).
 */
@Component
public class ScheduledJobWatch implements SchedulingConfigurer, ObservationHandler<ScheduledTaskObservationContext> {

    private static final String STARTED = ScheduledJobWatch.class.getName() + ".started";

    private final AdminAlerts alerts;
    private final JobRuns runs;
    private final ModuleLogRouter modules;

    public ScheduledJobWatch(AdminAlerts alerts, JobRuns runs, ModuleLogRouter modules) {
        this.modules = modules;
        this.alerts = alerts;
        this.runs = runs;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        var registry = ObservationRegistry.create();
        registry.observationConfig().observationHandler(this);
        registrar.setObservationRegistry(registry);
    }

    @Override
    public void onStart(ScheduledTaskObservationContext context) {
        context.put(STARTED, Instant.now());
        RunningJob.set(label(context), context.getTargetClass());
    }

    @Override
    public void onStop(ScheduledTaskObservationContext context) {
        RunningJob.clear();
        var method = context.getMethod();
        var key = key(context);
        var label = label(context);
        var error = context.getError();
        var message = error == null ? null : error.getClass().getSimpleName() + ": " + error.getMessage();
        var scheduled = method.getAnnotation(Scheduled.class);
        var onCalendar = scheduled != null && !scheduled.cron().isEmpty();
        var module = modules.ofJob(context.getTargetClass());
        if (module.isPresent()) {
            if (error != null || onCalendar) {
                modules.write(module.get(), new ModuleLogRecord(ModuleLogRecord.Kind.JOB, label, message, error != null,
                        null, null, null, null, null, null, 1, Instant.now()));
            }
            return;
        }
        if (error != null) {
            var title = "예약 작업 실패: " + label;
            if (DatabaseErrors.noConnection(error)) {
                alerts.missed(title);
            } else {
                alerts.raise(AdminAlerts.JOB_FAILED, key, title, ErrorPlace.of(error)
                        + "\n자세한 내용은 '시스템 상태'의 예약 작업과 앱 로그에서 확인하세요.");
            }
        }
        if (onCalendar) {
            Instant started = context.getOrDefault(STARTED, Instant.now());
            runs.record(key, label, started, Instant.now(), error == null, message);
        }
    }

    private static String key(ScheduledTaskObservationContext context) {
        return context.getTargetClass().getSimpleName() + "." + context.getMethod().getName();
    }

    private static String label(ScheduledTaskObservationContext context) {
        var method = context.getMethod();
        return method.isAnnotationPresent(JobLabel.class) ? method.getAnnotation(JobLabel.class).value() : key(context);
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ScheduledTaskObservationContext;
    }
}
