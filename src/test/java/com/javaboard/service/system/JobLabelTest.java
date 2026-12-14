package com.javaboard.service.system;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** Every {@code @Scheduled} method is named for the system status screen with {@link JobLabel}. */
class JobLabelTest {

    @Test
    void everyScheduledMethodHasALabel() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
        var missing = new ArrayList<String>();
        int scheduled = 0;
        for (var bean : scanner.findCandidateComponents("com.javaboard")) {
            var type = ClassUtils.forName(bean.getBeanClassName(), getClass().getClassLoader());
            for (var method : type.getDeclaredMethods()) {
                if (method.isAnnotationPresent(Scheduled.class)) {
                    scheduled++;
                    if (!method.isAnnotationPresent(JobLabel.class)) {
                        missing.add(type.getSimpleName() + "." + method.getName());
                    }
                }
            }
        }
        assertThat(scheduled).isGreaterThan(10);
        assertThat(missing).isEmpty();
    }
}
