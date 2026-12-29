package com.javaboard.service.system;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * What a {@code @Scheduled} method does, as the system status screen names it ({@link SystemStatusService}). Every
 * scheduled method carries one ({@code JobLabelTest}).
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface JobLabel {

    String value();

    /** For a {@code cron} job that runs every few minutes: {@link JobRuns} keeps only its failures. */
    boolean frequent() default false;
}
