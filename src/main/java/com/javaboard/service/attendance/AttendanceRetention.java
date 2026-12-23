package com.javaboard.service.attendance;

import com.javaboard.service.partition.RetainedLogs;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the attendance checks ({@code attendance_checks}, partitioned by month of {@code check_date} on PostgreSQL,
 * V100) for {@value #KEY} months; older months are dropped on the 15th with the logs (사용자 결정 2026-12-20). At
 * least two months, so the streak and this and last month's rankings always have their days.
 */
@Component
public class AttendanceRetention implements RetainedLogs {

    public static final String KEY = "log.attendance_retention_months";

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of("attendance_checks"), DEFAULT_MONTHS, LEAST_MONTHS,
                "출석 기록을 보관할 개월 수 (3~120)"));
    }
}
