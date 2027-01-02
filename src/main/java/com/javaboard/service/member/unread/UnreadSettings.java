package com.javaboard.service.member.unread;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/** How often the kept unread counts are set again from real counts when a member signs in ({@value #SYNC_HOURS_KEY}). */
@Component
public class UnreadSettings implements SiteSettingDefinitions {

    public static final String SYNC_HOURS_KEY = "member.unread_sync_hours";
    private static final NumberSetting SYNC_HOURS = new NumberSetting(SYNC_HOURS_KEY, 24,
            1, 720);

    private final CachedSetting<Integer> syncHours;

    public UnreadSettings(SettingCache settings) {
        this.syncHours = settings.number(SYNC_HOURS);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SERVER;
    }

    /** Not one of the database's limits: as open to other administrators as before it came to this group. */
    @Override
    public boolean superAdminOnly(String key) {
        return false;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SYNC_HOURS.definition(
                "로그인할 때 안 읽은 알림·쪽지 수를 실제 개수로 다시 맞출 간격(시간, 1~720). 목록을 열 때는 늘 맞춤",
                "안 읽은 수를 다시 맞출 간격은 1~720시간 사이의 정수로 입력하세요."));
    }

    public int syncHours() {
        return syncHours.get();
    }
}
