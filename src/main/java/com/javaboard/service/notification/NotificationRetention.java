package com.javaboard.service.notification;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.system.JobLabel;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.notification.NotificationRepository;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Removes notifications older than {@value #RETENTION_KEY} days (read or not), lowering the members' kept unread
 * counts by the unread ones removed, in the same transaction.
 */
@Component
public class NotificationRetention implements SiteSettingDefinitions {

    public static final String RETENTION_KEY = "notification.retention_days";
    private static final NumberSetting RETENTION = new NumberSetting(RETENTION_KEY, 90,
            1, 3650);

    private final NotificationRepository notifications;
    private final UnreadCounters counters;
    private final NewTransaction transaction;
    private final CachedSetting<Integer> retentionDays;

    public NotificationRetention(NotificationRepository notifications, UnreadCounters counters, NewTransaction transaction,
                                 SettingCache settings) {
        this.notifications = notifications;
        this.counters = counters;
        this.transaction = transaction;
        this.retentionDays = settings.number(RETENTION);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.KEEPING;
    }

    /** No record of the site's: as open to other administrators as before it came to this group. */
    @Override
    public boolean superAdminOnly(String key) {
        return false;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(RETENTION.definition("알림을 보관할 날짜 수 (1~3650). 지난 알림은 읽지 않았어도 지움",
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
}
