package com.javaboard.service.banner;

import com.javaboard.service.partition.RetainedLogs;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the daily banner counts ({@code banner_daily_stats}), those of deleted banners too, for {@value #KEY} months; older
 * monthly partitions are dropped on the 15th with the other logs (사용자 결정 2026-12-24: 1 year by default).
 */
@Component
public class BannerStatsRetention implements RetainedLogs {

    public static final String KEY = "log.banner_stats_retention_months";
    static final int MONTHS = 12;

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of("banner_daily_stats"), MONTHS, LEAST_MONTHS,
                "배너 통계(날짜별 노출·클릭, 삭제한 배너 포함)를 보관할 개월 수 (3~120)"));
    }
}
