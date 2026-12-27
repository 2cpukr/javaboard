package com.javaboard.service.attachment;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.attachment.UploadUsage;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.UploadUsageRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * Each member's daily upload limits (site settings {@value #COUNT_KEY}, default {@value #DEFAULT_COUNT} files, and
 * {@value #MEGABYTES_KEY}, default {@value #DEFAULT_MEGABYTES} MB; 0 turns one off): web editor images and post
 * attachments, from the web and the app, all count, whether or not they stay in a post. The day is the storage time
 * zone's. Usage is added in a transaction of its own before the files are written, so a refused or failed save still
 * counts what was sent. Visitors' uploads (no member) are not counted. Past days are kept for the
 * administrators' screen ({@link UploadUsageRetention}).
 */
@Component
public class UploadQuota implements SiteSettingDefinitions, AppliedLimits {

    public static final String COUNT_KEY = "attachment.daily_upload_count";
    public static final String MEGABYTES_KEY = "attachment.daily_upload_mb";
    static final int DEFAULT_COUNT = 100;
    static final int DEFAULT_MEGABYTES = 200;
    private static final long MEGABYTE = 1024L * 1024;
    private static final NumberSetting COUNT = new NumberSetting(COUNT_KEY, DEFAULT_COUNT, 0, 100_000);
    private static final NumberSetting MEGABYTES = new NumberSetting(MEGABYTES_KEY, DEFAULT_MEGABYTES,
            0, 1_000_000);

    private final UploadUsageRepository usage;
    private final UpdateOrInsert updateOrInsert;
    private final NewTransaction transaction;
    private final StorageTimeZone storageTimeZone;
    private final CachedSetting<Integer> maxCount;
    private final CachedSetting<Integer> maxMegabytes;

    public UploadQuota(UploadUsageRepository usage, UpdateOrInsert updateOrInsert, NewTransaction transaction,
                       StorageTimeZone storageTimeZone, SettingCache settings) {
        this.usage = usage;
        this.updateOrInsert = updateOrInsert;
        this.transaction = transaction;
        this.storageTimeZone = storageTimeZone;
        this.maxCount = settings.number(COUNT);
        this.maxMegabytes = settings.number(MEGABYTES);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ATTACHMENT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                COUNT.definition(
                        "회원 한 명이 하루에 올릴 수 있는 파일 수 (첨부 파일, 글·댓글·쪽지 사진, 내 글 모음 그림 합계, 지운 것도 셈, 0이면 제한 없음)",
                        "하루 업로드 수는 0~100000 사이의 정수로 입력하세요."),
                MEGABYTES.definition(
                        "회원 한 명이 하루에 올릴 수 있는 용량(MB) (첨부 파일, 글·댓글·쪽지 사진, 내 글 모음 그림 합계, 지운 것도 셈, 0이면 제한 없음)",
                        "하루 업로드 용량은 0~1000000 사이의 정수(MB)로 입력하세요."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        var conditions = new ArrayList<>(AppliedLimit.most("하루", maxCount.get(), "개"));
        conditions.addAll(AppliedLimit.most("하루", maxMegabytes.get(), "MB"));
        return List.of(AppliedLimit.feature(160, "첨부", "올리기(첨부 파일·사진)", AppliedLimit.PER_MEMBER, conditions,
                AppliedLimit.UNTIL_TOMORROW, COUNT_KEY));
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
        IntSupplier update = () -> usage.add(memberId, day, count, bytes, countLimit, byteLimit);
        if (updated(update)) {
            return true;
        }
        if (usage.findByUserIdAndUsageDate(memberId, day).isPresent()) {
            // The row may be a moment old, made by another picture sent at the same time: refused only when a second
            // try finds no room either.
            return updated(update);
        }
        return updateOrInsert.apply(update, () -> new UploadUsage(memberId, day, count, bytes));
    }

    private boolean updated(IntSupplier update) {
        Integer rows = transaction.get(update::getAsInt);
        return rows != null && rows > 0;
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
}
