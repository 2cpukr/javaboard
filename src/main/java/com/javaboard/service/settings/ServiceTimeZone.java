package com.javaboard.service.settings;

import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * The service's time zone ({@code site_settings.site.time_zone}), in which times are shown to people. It is separate
 * from the server's own time zone, so the service can run on a server set to UTC (or anything else).
 * Kept in memory for {@code javaboard.site.time-zone-cache-ttl} (default 60s) and dropped as soon as the setting is
 * saved ({@link SiteSettingChangedEvent}); another server instance sees a change within the TTL.
 */
@Component
public class ServiceTimeZone implements SiteSettingDefinitions {

    public static final String KEY = "site.time_zone";
    public static final ZoneId DEFAULT = ZoneId.of("Asia/Seoul");

    private final CachedSetting<ZoneId> setting;

    public ServiceTimeZone(SiteSettingRepository repository,
                           @Value("${javaboard.site.time-zone-cache-ttl:60s}") Duration cacheTtl) {
        this.setting = new CachedSetting<>(repository, KEY, ServiceTimeZone::parse, DEFAULT, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", DEFAULT.getId(),
                "서비스 시간대: 화면에 보이는 시각의 기준 (예: Asia/Seoul, UTC)",
                value -> parse(value).map(ZoneId::getId), "올바른 시간대가 아닙니다. 예: Asia/Seoul, UTC"));
    }

    /** The configured zone; {@link #DEFAULT} when the setting is missing or not a valid zone ID. */
    @Transactional(readOnly = true)
    public ZoneId zone() {
        return setting.get();
    }

    /** Drops the remembered value, so the next call reads the database again. */
    public void evict() {
        setting.evict();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            evict();
        }
    }

    /**
     * A zone ID such as {@code Asia/Seoul}, {@code UTC} or {@code +09:00}. Three-letter abbreviations like {@code KST}
     * are not accepted: most are ambiguous.
     */
    public static Optional<ZoneId> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(ZoneId.of(value.strip()));
        } catch (DateTimeException invalid) {
            return Optional.empty();
        }
    }
}
