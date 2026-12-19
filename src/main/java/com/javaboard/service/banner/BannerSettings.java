package com.javaboard.service.banner;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * How often the impressions and clicks counted in memory are written to {@code banner_daily_stats}
 * ({@value #FLUSH_KEY}, seconds). Administrators set it on the banner screen; saving goes through
 * {@link SiteSettingService}, so it is checked and audited like any setting.
 */
@Component
public class BannerSettings implements SiteSettingDefinitions {

    public static final String FLUSH_KEY = "banner.stats_flush_seconds";
    public static final int DEFAULT_FLUSH_SECONDS = 60;
    public static final int MIN_FLUSH_SECONDS = 5;
    public static final int MAX_FLUSH_SECONDS = 3600;

    private final CachedSetting<Integer> flushSeconds;
    private final SiteSettingService settings;

    public BannerSettings(SiteSettingRepository repository, @Lazy SiteSettingService settings,
                          @Value("${javaboard.banner.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.settings = settings;
        this.flushSeconds = new CachedSetting<>(repository, FLUSH_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN_FLUSH_SECONDS, MAX_FLUSH_SECONDS,
                        DEFAULT_FLUSH_SECONDS)), DEFAULT_FLUSH_SECONDS, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public String settingsPage() {
        return "/admin/banners";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(FLUSH_KEY, DEFAULT_FLUSH_SECONDS, MIN_FLUSH_SECONDS, MAX_FLUSH_SECONDS,
                "배너 노출·클릭 수를 메모리에 모았다가 DB에 반영하는 주기(초, " + MIN_FLUSH_SECONDS + "~" + MAX_FLUSH_SECONDS + ")",
                "통계 반영 주기는 " + MIN_FLUSH_SECONDS + "~" + MAX_FLUSH_SECONDS + "초 사이의 정수여야 합니다."));
    }

    @Transactional(readOnly = true)
    public int flushSeconds() {
        return flushSeconds.get();
    }

    /** Saves a new interval (checked and audited as SITE_SETTING_UPDATE). */
    @Transactional
    public int changeFlushSeconds(int seconds) {
        settings.updateSetting(new SiteSettingUpdateRequest(FLUSH_KEY, String.valueOf(seconds), "NUMBER", null));
        return seconds;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (FLUSH_KEY.equals(event.key())) {
            flushSeconds.evict();
        }
    }
}
