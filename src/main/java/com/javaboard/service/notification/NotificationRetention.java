package com.javaboard.service.notification;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.system.JobLabel;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.notification.NotificationRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Removes notifications older than {@value #RETENTION_KEY} days (read or not), lowering the members' kept unread
 * counts by the unread ones removed, in the same transaction.
 */
@Component
public class NotificationRetention implements SiteSettingDefinitions {

    public static final String RETENTION_KEY = "notification.retention_days";
    static final int DEFAULT_RETENTION_DAYS = 90;
    static final int MIN_RETENTION_DAYS = 1;
    static final int MAX_RETENTION_DAYS = 3650;

    private final NotificationRepository notifications;
    private final UnreadCounters counters;
    private final NewTransaction transaction;
    private final CachedSetting<Integer> retentionDays;

    public NotificationRetention(NotificationRepository notifications, UnreadCounters counters, NewTransaction transaction,
                                 SiteSettingRepository settings,
                                 @Value("${javaboard.notification.settings-cache-ttl:60s}") Duration ttl) {
        this.notifications = notifications;
        this.counters = counters;
        this.transaction = transaction;
        this.retentionDays = new CachedSetting<>(settings, RETENTION_KEY, value -> Optional.of(SiteSettingDefinition
                .clampedNumber(value, MIN_RETENTION_DAYS, MAX_RETENTION_DAYS, DEFAULT_RETENTION_DAYS)),
                DEFAULT_RETENTION_DAYS, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MESSAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(RETENTION_KEY, DEFAULT_RETENTION_DAYS, MIN_RETENTION_DAYS,
                MAX_RETENTION_DAYS, "알림을 보관할 날짜 수 (1~3650). 지난 알림은 읽지 않았어도 지움",
                "알림 보관 기간은 1~3650일 사이의 정수로 입력하세요."));
    }

    public int retentionDays() {
        return retentionDays.get();
    }

    /** Removes the notifications older than the retention period; returns how many. */
    @JobLabel("오래된 알림 지우기")
    @Scheduled(fixedDelayString = "${javaboard.notification.cleanup-interval:6h}")
    public int removeOld() {
        var before = Instant.now().minus(Duration.ofDays(retentionDays()));
        return transaction.get(() -> {
            for (var row : notifications.countUnreadBefore(before)) {
                counters.add((Long) row[0], UnreadKind.NOTIFICATION, -((Number) row[1]).intValue());
            }
            return notifications.deleteBefore(before);
        });
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (RETENTION_KEY.equals(event.key())) {
            retentionDays.evict();
        }
    }
}
