package com.javaboard.service.errorlog;

import com.javaboard.service.partition.RetainedLogs;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the server error records ({@code error_logs}) and the counts of 404s and 403s ({@code not_found_logs}) for
 * {@value #KEY} months; older monthly partitions are dropped on the 15th with the other logs (사용자 결정 2026-12-20).
 */
@Component
public class ErrorLogRetention implements RetainedLogs {

    public static final String KEY = "log.error_retention_months";

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of("error_logs", "not_found_logs"), DEFAULT_MONTHS, EVIDENCE_MONTHS,
                "오류 기록(서버 오류 500, 없는 주소 404, 권한 없음 403)을 보관할 개월 수 (12~120)"));
    }
}
