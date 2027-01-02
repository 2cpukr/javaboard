package com.javaboard.service.attachment;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.attachment.UploadUsageRepository;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.PeriodText;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.settings.StoredSettings;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * How long the members' daily upload usage ({@code upload_usage}, the upload usage screen) is kept, in months set by the
 * administrator ({@value #KEY}, default {@value #DEFAULT_MONTHS}), and the nightly job that deletes the days older than
 * that. The table is small (one row per member and day with uploads) and not partitioned, so it is cleaned row by row.
 */
@Component
public class UploadUsageRetention implements SiteSettingDefinitions {

    public static final String KEY = "log.upload_usage_retention_months";
    static final int DEFAULT_MONTHS = 12;
    static final int MIN_MONTHS = 3;
    static final int MAX_MONTHS = 120;
    private static final NumberSetting MONTHS = new NumberSetting(KEY, DEFAULT_MONTHS, MIN_MONTHS, MAX_MONTHS);
    private static final String RANGE = PeriodText.months(MIN_MONTHS, MAX_MONTHS);

    private final UploadUsageRepository usage;
    private final StoredSettings settings;
    private final StorageTimeZone storageTimeZone;

    public UploadUsageRetention(UploadUsageRepository usage, StoredSettings settings, StorageTimeZone storageTimeZone) {
        this.usage = usage;
        this.settings = settings;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.KEEPING;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(MONTHS.months(
                "회원별 하루 업로드 사용량(파일 수, 용량)을 보관할 기간 (" + RANGE + ", 기본 " + PeriodText.months(DEFAULT_MONTHS)
                        + "). 매일 새벽에 기간이 지난 날을 지움",
                "업로드 사용량 보관 기간은 " + RANGE + " 사이의 정수여야 합니다."));
    }

    public int months() {
        return settings.number(MONTHS);
    }

    /** Deletes the days older than the period; returns how many rows went. */
    @JobLabel("보관 기간 지난 업로드 사용량 지우기")
    @Scheduled(cron = "${javaboard.attachment.usage-retention-cron:0 45 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public int removeOld() {
        return usage.deleteBefore(LocalDate.now(storageTimeZone.zone()).minusMonths(months()));
    }
}
