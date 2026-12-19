package com.javaboard.service.attachment;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.AttachmentDownloadRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * How many attachments (downloads and "원본 보기") each member, or each address for visitors, may take a day: site
 * settings {@value #COUNT_KEY} and {@value #MEGABYTES_KEY} (0, the default, means no limit), counted from the
 * download history ({@code attachment_downloads}) since the start of the day in the storage time zone. Pictures shown
 * in posts are not counted; administrators and board managers have no limit. Past a limit the request is refused
 * (429) before anything is sent or recorded.
 */
@Component
public class DownloadQuota implements SiteSettingDefinitions {

    public static final String COUNT_KEY = "attachment.daily_download_count";
    public static final String MEGABYTES_KEY = "attachment.daily_download_mb";
    static final int MAX_COUNT = 100_000;
    static final int MAX_MEGABYTES = 1_000_000;
    private static final long MEGABYTE = 1024L * 1024;

    private final AttachmentDownloadRepository downloads;
    private final StorageTimeZone storageTimeZone;
    private final CachedSetting<Integer> maxCount;
    private final CachedSetting<Integer> maxMegabytes;

    public DownloadQuota(AttachmentDownloadRepository downloads, StorageTimeZone storageTimeZone,
                         SiteSettingRepository settings,
                         @Value("${javaboard.attachment.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.downloads = downloads;
        this.storageTimeZone = storageTimeZone;
        this.maxCount = new CachedSetting<>(settings, COUNT_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_COUNT, 0)), 0, settingsCacheTtl);
        this.maxMegabytes = new CachedSetting<>(settings, MEGABYTES_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_MEGABYTES, 0)), 0, settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ATTACHMENT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.number(COUNT_KEY, 0, 0, MAX_COUNT,
                        "회원 한 명(비회원은 IP 하나)이 하루에 받을 수 있는 첨부 파일 수 (받기·원본 보기 합계, 0이면 제한 없음)",
                        "하루 다운로드 수는 0~100000 사이의 정수로 입력하세요."),
                SiteSettingDefinition.number(MEGABYTES_KEY, 0, 0, MAX_MEGABYTES,
                        "회원 한 명(비회원은 IP 하나)이 하루에 받을 수 있는 첨부 파일 용량(MB) (받기·원본 보기 합계, 0이면 제한 없음)",
                        "하루 다운로드 용량은 0~1000000 사이의 정수(MB)로 입력하세요."));
    }

    /** Refuses (429) a file of {@code bytes} when it would pass today's limits; nothing to check when both are 0. */
    public void check(Long memberId, String ipAddress, boolean staff, long bytes) {
        int countLimit = maxCount.get();
        int megabytesLimit = maxMegabytes.get();
        if (staff || (countLimit == 0 && megabytesLimit == 0)) {
            return;
        }
        var since = LocalDate.now(storageTimeZone.zone()).atStartOfDay(storageTimeZone.zone()).toInstant();
        var used = memberId != null ? downloads.totalsOfMember(memberId, since) : downloads.totalsOfVisitor(ipAddress, since);
        if (countLimit > 0 && used.count() >= countLimit) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,
                    "오늘 받을 수 있는 파일 수(" + countLimit + "개)를 모두 받았습니다. 내일 다시 받아 주세요.");
        }
        long byteLimit = megabytesLimit * MEGABYTE;
        if (megabytesLimit > 0 && used.bytes() + bytes > byteLimit) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "오늘 받을 수 있는 용량("
                    + AttachmentNames.size(byteLimit) + ")을 넘습니다. 남은 용량은 "
                    + AttachmentNames.size(Math.max(0, byteLimit - used.bytes())) + "입니다.");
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
