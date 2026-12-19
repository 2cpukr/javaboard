package com.javaboard.service.search;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.search.DailySearchStatRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * How long the daily keyword counts ({@code daily_search_stats}, the search statistics screen) are kept, in months set
 * by the administrator ({@value #KEY}, default {@value #DEFAULT_MONTHS}), and the nightly job that deletes the days
 * older than that. The table is small (one row per day, board and keyword) and not partitioned, so it is cleaned row by
 * row, one day's worth each night. The searches themselves ({@code search_logs}) have their own period in
 * {@code LogRetention}.
 */
@Component
public class SearchStatsRetention implements SiteSettingDefinitions {

    public static final String KEY = "log.search_stats_retention_months";
    static final int DEFAULT_MONTHS = 24;
    static final int MIN_MONTHS = 1;
    static final int MAX_MONTHS = 120;

    private final DailySearchStatRepository stats;
    private final SiteSettingRepository settings;
    private final StorageTimeZone storageTimeZone;

    public SearchStatsRetention(DailySearchStatRepository stats, SiteSettingRepository settings,
                                StorageTimeZone storageTimeZone) {
        this.stats = stats;
        this.settings = settings;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOG;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT_MONTHS, MIN_MONTHS, MAX_MONTHS,
                "날짜별 검색어 집계(검색 통계)를 보관할 개월 수 (" + MIN_MONTHS + "~" + MAX_MONTHS + ", 기본 " + DEFAULT_MONTHS + ")",
                "검색어 집계 보관 기간은 " + MIN_MONTHS + "~" + MAX_MONTHS + " 사이의 정수여야 합니다."));
    }

    @JobLabel("보관 기간 지난 검색어 집계 지우기")
    @Scheduled(cron = "${javaboard.search.stats-retention-cron:0 40 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public void run() {
        removeBefore(LocalDate.now(storageTimeZone.zone()).minusMonths(months()));
    }

    /** Deletes the counts of days before {@code day}; returns how many rows went. */
    @Transactional
    public int removeBefore(LocalDate day) {
        return stats.deleteBefore(day);
    }

    int months() {
        return settings.findById(KEY).map(SiteSetting::getSettingValue)
                .map(value -> SiteSettingDefinition.clampedNumber(value, MIN_MONTHS, MAX_MONTHS, DEFAULT_MONTHS))
                .orElse(DEFAULT_MONTHS);
    }
}
