package com.javaboard.service.attachment;

import com.javaboard.service.system.JobLabel;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.repository.attachment.AttachmentDownloadRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.visitor.VisitorAgent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The download history ({@code attachment_downloads}): every download and original-image opening with the member
 * (none for visitors), IP address, User-Agent and time, kept {@value #RETENTION_KEY} days.
 */
@Component
public class AttachmentDownloadLog implements SiteSettingDefinitions {

    public static final String RETENTION_KEY = "attachment.download_log_retention_days";
    static final int DEFAULT_RETENTION_DAYS = 365;
    static final int MIN_RETENTION_DAYS = 1;
    static final int MAX_RETENTION_DAYS = 3650;

    private final AttachmentDownloadRepository downloads;
    private final NewTransaction transaction;
    private final CachedSetting<Integer> retentionDays;

    public AttachmentDownloadLog(AttachmentDownloadRepository downloads, NewTransaction transaction,
                                 SiteSettingRepository settings,
                                 @Value("${javaboard.attachment.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.downloads = downloads;
        this.transaction = transaction;
        this.retentionDays = new CachedSetting<>(settings, RETENTION_KEY, value -> Optional.of(SiteSettingDefinition
                .clampedNumber(value, MIN_RETENTION_DAYS, MAX_RETENTION_DAYS, DEFAULT_RETENTION_DAYS)),
                DEFAULT_RETENTION_DAYS, settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return "게시판";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(RETENTION_KEY, DEFAULT_RETENTION_DAYS, MIN_RETENTION_DAYS,
                MAX_RETENTION_DAYS, "첨부 파일 다운로드 기록(attachment_downloads)을 보관할 날짜 수 (1~3650)",
                "다운로드 기록 보관 기간은 1~3650일 사이의 정수로 입력하세요."));
    }

    public int retentionDays() {
        return retentionDays.get();
    }

    /** Records one download in the caller's transaction. */
    void record(ArticleAttachment attachment, Long boardId, AccessType type, Long userId, String ipAddress,
                String userAgent) {
        downloads.save(new AttachmentDownload(attachment, boardId, type, userId, ipAddress,
                VisitorAgent.forStorage(userAgent, AttachmentDownload.MAX_USER_AGENT)));
    }

    /** Deletes the rows older than the retention period. */
    @JobLabel("오래된 다운로드 기록 지우기")
    @Scheduled(fixedDelayString = "${javaboard.attachment.cleanup-interval:6h}")
    public void removeOld() {
        var before = Instant.now().minus(Duration.ofDays(retentionDays()));
        transaction.run(() -> downloads.deleteBefore(before));
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (RETENTION_KEY.equals(event.key())) {
            retentionDays.evict();
        }
    }
}
