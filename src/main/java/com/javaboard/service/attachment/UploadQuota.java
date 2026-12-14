package com.javaboard.service.attachment;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.attachment.UploadUsage;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.UploadUsageRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Each member's daily upload limits (site settings {@value #COUNT_KEY}, default {@value #DEFAULT_COUNT} files, and
 * {@value #MEGABYTES_KEY}, default {@value #DEFAULT_MEGABYTES} MB; 0 turns one off): web editor images and post
 * attachments, from the web and the app, all count, whether or not they stay in a post. The day is the storage time
 * zone's. Usage is added in a transaction of its own before the files are written, so a refused or failed save still
 * counts what was sent. Visitors' uploads (no member) are not counted. Usage older than {@value #KEEP_DAYS} days is
 * deleted.
 */
@Component
public class UploadQuota implements SiteSettingDefinitions {

    public static final String COUNT_KEY = "attachment.daily_upload_count";
    public static final String MEGABYTES_KEY = "attachment.daily_upload_mb";
    static final int DEFAULT_COUNT = 100;
    static final int DEFAULT_MEGABYTES = 200;
    static final int MAX_COUNT = 100_000;
    static final int MAX_MEGABYTES = 1_000_000;
    /** How many days of usage are kept for the administrators' screen. */
    public static final int KEEP_DAYS = 30;
    private static final long MEGABYTE = 1024L * 1024;
    private static final Logger log = LoggerFactory.getLogger(UploadQuota.class);

    private final UploadUsageRepository usage;
    private final UpdateOrInsert updateOrInsert;
    private final NewTransaction transaction;
    private final StorageTimeZone storageTimeZone;
    private final CachedSetting<Integer> maxCount;
    private final CachedSetting<Integer> maxMegabytes;

    public UploadQuota(UploadUsageRepository usage, UpdateOrInsert updateOrInsert, NewTransaction transaction,
                       StorageTimeZone storageTimeZone, SiteSettingRepository settings,
                       @Value("${javaboard.attachment.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.usage = usage;
        this.updateOrInsert = updateOrInsert;
        this.transaction = transaction;
        this.storageTimeZone = storageTimeZone;
        this.maxCount = new CachedSetting<>(settings, COUNT_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_COUNT, DEFAULT_COUNT)),
                DEFAULT_COUNT, settingsCacheTtl);
        this.maxMegabytes = new CachedSetting<>(settings, MEGABYTES_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_MEGABYTES, DEFAULT_MEGABYTES)),
                DEFAULT_MEGABYTES, settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return "게시판";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.number(COUNT_KEY, DEFAULT_COUNT, 0, MAX_COUNT,
                        "회원 한 명이 하루에 올릴 수 있는 파일 수 (편집기 이미지·첨부 파일 합계, 0이면 제한 없음)",
                        "하루 업로드 수는 0~100000 사이의 정수로 입력하세요."),
                SiteSettingDefinition.number(MEGABYTES_KEY, DEFAULT_MEGABYTES, 0, MAX_MEGABYTES,
                        "회원 한 명이 하루에 올릴 수 있는 용량(MB) (편집기 이미지·첨부 파일 합계, 0이면 제한 없음)",
                        "하루 업로드 용량은 0~1000000 사이의 정수(MB)로 입력하세요."));
    }

    /** The daily file limit (0: none). */
    public int countLimit() {
        return maxCount.get();
    }

    /** The daily size limit in MB (0: none). */
    public int megabytesLimit() {
        return maxMegabytes.get();
    }

    /** Today in the storage time zone: the day usage is counted on. */
    public LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    /**
     * Counts {@code count} files of {@code bytes} in all against the member's day, or refuses them (429, with what is
     * left) when a limit would be passed. Does nothing for a visitor ({@code memberId} null) or no files.
     */
    public void use(Long memberId, int count, long bytes) {
        if (memberId == null || count <= 0) {
            return;
        }
        int countLimit = countLimit() == 0 ? Integer.MAX_VALUE : countLimit();
        long byteLimit = megabytesLimit() == 0 ? Long.MAX_VALUE : megabytesLimit() * MEGABYTE;
        var day = today();
        if (count > countLimit || bytes > byteLimit || !add(memberId, day, count, bytes, countLimit, byteLimit)) {
            throw refused(memberId, day, count, countLimit, byteLimit);
        }
    }

    /** Adds to the day's row within the limits, or makes the row (the day's first uploads); false past a limit. */
    private boolean add(Long memberId, LocalDate day, int count, long bytes, int countLimit, long byteLimit) {
        Integer added = transaction.get(() -> usage.add(memberId, day, count, bytes, countLimit, byteLimit));
        if (added != null && added > 0) {
            return true;
        }
        if (usage.findByUserIdAndUsageDate(memberId, day).isPresent()) {
            return false;
        }
        return updateOrInsert.apply(() -> usage.add(memberId, day, count, bytes, countLimit, byteLimit),
                () -> new UploadUsage(memberId, day, count, bytes));
    }

    private BusinessException refused(Long memberId, LocalDate day, int count, int countLimit, long byteLimit) {
        var used = usage.findByUserIdAndUsageDate(memberId, day);
        int countLeft = Math.max(0, countLimit - used.map(UploadUsage::getUploadCount).orElse(0));
        long bytesLeft = Math.max(0, byteLimit - used.map(UploadUsage::getUploadBytes).orElse(0L));
        String message;
        if (count > countLeft) {
            message = countLeft == 0
                    ? "오늘 올릴 수 있는 파일 수(" + countLimit + "개)를 모두 썼습니다. 내일 다시 올려 주세요."
                    : "오늘은 파일을 " + countLeft + "개만 더 올릴 수 있습니다(하루 " + countLimit + "개).";
        } else {
            message = "오늘 올릴 수 있는 용량(" + AttachmentNames.size(byteLimit) + ")을 넘습니다. 남은 용량은 "
                    + AttachmentNames.size(bytesLeft) + "입니다.";
        }
        return new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "files", message);
    }

    /** Deletes usage older than {@value #KEEP_DAYS} days; returns how many rows. */
    @Scheduled(fixedDelayString = "${javaboard.attachment.usage-cleanup-interval:6h}")
    public int removeOld() {
        try {
            var before = today().minusDays(KEEP_DAYS);
            Integer removed = transaction.get(() -> usage.deleteBefore(before));
            return removed == null ? 0 : removed;
        } catch (RuntimeException e) {
            log.warn("Could not remove old upload usage: {}", e.toString());
            return 0;
        }
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (COUNT_KEY.equals(event.key())) {
            maxCount.evict();
        } else if (MEGABYTES_KEY.equals(event.key())) {
            maxMegabytes.evict();
        }
    }
}
