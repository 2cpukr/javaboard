package com.javaboard.service.popup;

import com.javaboard.service.partition.RetainedLogs;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the daily popup counts ({@code popup_daily_stats}), those of deleted popups too, for {@value #KEY} months; older
 * monthly partitions are dropped on the 15th with the other logs (사용자 결정 2026-12-24: 1 year by default).
 */
@Component
public class PopupStatsRetention implements RetainedLogs {

    public static final String KEY = "log.popup_stats_retention_months";
    static final int MONTHS = 12;

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of("popup_daily_stats"), MONTHS, LEAST_MONTHS,
                "팝업 통계(날짜별 노출·클릭·다시 보지 않기, 삭제한 팝업 포함)를 보관할 개월 수 (3~120)"));
    }
}
