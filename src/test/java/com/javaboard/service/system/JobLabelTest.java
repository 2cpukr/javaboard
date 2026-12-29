package com.javaboard.service.system;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every {@code @Scheduled} method is named for the system status screen with {@link JobLabel}, and one whose
 * {@code cron} runs more often than hourly is marked {@link JobLabel#frequent}, so {@link JobRuns} does not fill up.
 */
class JobLabelTest {

    @Test
    void everyScheduledMethodHasALabel() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
        var missing = new ArrayList<String>();
        var unmarked = new ArrayList<String>();
        int scheduled = 0;
        for (var bean : scanner.findCandidateComponents("com.javaboard")) {
            var type = ClassUtils.forName(bean.getBeanClassName(), getClass().getClassLoader());
            for (var method : type.getDeclaredMethods()) {
                if (method.isAnnotationPresent(Scheduled.class)) {
                    scheduled++;
                    if (!method.isAnnotationPresent(JobLabel.class)) {
                        missing.add(type.getSimpleName() + "." + method.getName());
                    } else if (moreThanHourly(method.getAnnotation(Scheduled.class).cron())
                            != method.getAnnotation(JobLabel.class).frequent()) {
                        unmarked.add(type.getSimpleName() + "." + method.getName());
                    }
                }
            }
        }
        assertThat(scheduled).isGreaterThan(10);
        assertThat(missing).isEmpty();
        assertThat(unmarked).isEmpty();
    }

    /** Whether the cron expression, or the default in {@code ${name:default}}, runs again within the hour. */
    private static boolean moreThanHourly(String cron) {
        if (cron.isEmpty()) {
            return false;
        }
        var expression = CronExpression.parse(cron.replaceAll("^\\$\\{[^:]+:(.*)}$", "$1"));
        var first = expression.next(LocalDateTime.of(2026, 1, 1, 0, 0));
        return Duration.between(first, expression.next(first)).compareTo(Duration.ofHours(1)) < 0;
    }
}
