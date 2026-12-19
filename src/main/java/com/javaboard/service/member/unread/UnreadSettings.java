package com.javaboard.service.member.unread;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** How often the kept unread counts are set again from real counts when a member signs in ({@value #SYNC_HOURS_KEY}). */
@Component
public class UnreadSettings implements SiteSettingDefinitions {

    public static final String SYNC_HOURS_KEY = "member.unread_sync_hours";
    static final int DEFAULT_SYNC_HOURS = 24;
    static final int MIN_SYNC_HOURS = 1;
    static final int MAX_SYNC_HOURS = 720;

    private final CachedSetting<Integer> syncHours;

    public UnreadSettings(SiteSettingRepository settings,
                          @Value("${javaboard.member.settings-cache-ttl:60s}") Duration ttl) {
        this.syncHours = new CachedSetting<>(settings, SYNC_HOURS_KEY, value -> Optional.of(SiteSettingDefinition
                .clampedNumber(value, MIN_SYNC_HOURS, MAX_SYNC_HOURS, DEFAULT_SYNC_HOURS)), DEFAULT_SYNC_HOURS, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MESSAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(SYNC_HOURS_KEY, DEFAULT_SYNC_HOURS, MIN_SYNC_HOURS, MAX_SYNC_HOURS,
                "로그인할 때 안 읽은 알림·쪽지 수를 실제 개수로 다시 맞출 간격(시간, 1~720). 목록을 열 때는 늘 맞춤",
                "안 읽은 수를 다시 맞출 간격은 1~720시간 사이의 정수로 입력하세요."));
    }

    public int syncHours() {
        return syncHours.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (SYNC_HOURS_KEY.equals(event.key())) {
            syncHours.evict();
        }
    }
}
