package com.javaboard.service.slowquery;

import com.javaboard.service.partition.RetainedLogs;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the slow query records ({@code slow_query_logs}) for {@value #KEY} months; older monthly partitions are
 * dropped on the 15th with the other logs.
 */
@Component
public class SlowQueryRetention implements RetainedLogs {

    public static final String KEY = "log.slow_query_retention_months";

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of("slow_query_logs"), DEFAULT_MONTHS, LEAST_MONTHS,
                "느린 쿼리 기록(취소된 쿼리, 느린 쿼리)을 보관할 개월 수 (3~120)"));
    }
}
