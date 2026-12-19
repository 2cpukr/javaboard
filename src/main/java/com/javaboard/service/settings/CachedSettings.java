package com.javaboard.service.settings;

import com.javaboard.repository.settings.SiteSettingRepository;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A feature's {@link CachedSetting}s made in one place with one TTL, so its settings class only names them and passes
 * {@link SiteSettingChangedEvent}s to {@link #evict(String)} (from a {@code @TransactionalEventListener}).
 */
public final class CachedSettings {

    private final SiteSettingRepository repository;
    private final Duration ttl;
    private final List<CachedSetting<?>> all = new ArrayList<>();

    public CachedSettings(SiteSettingRepository repository, Duration ttl) {
        this.repository = repository;
        this.ttl = ttl;
    }

    /** A true/false setting. */
    public CachedSetting<Boolean> flag(String key, boolean defaultValue) {
        return keep(new CachedSetting<>(repository, key, value -> Optional.of(Boolean.parseBoolean(value)), defaultValue, ttl));
    }

    /** A whole number, the default when it is missing or out of {@code min..max}. */
    public CachedSetting<Integer> number(String key, int min, int max, int defaultValue) {
        return keep(new CachedSetting<>(repository, key,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, min, max, defaultValue)), defaultValue, ttl));
    }

    /** Text, stripped; the default when it is missing or blank. */
    public CachedSetting<String> text(String key, String defaultValue) {
        return keep(new CachedSetting<>(repository, key,
                value -> Optional.ofNullable(value).map(String::strip).filter(text -> !text.isEmpty()), defaultValue, ttl));
    }

    /** Forgets the cached value of the setting with this key, if it is one of these. */
    public void evict(String key) {
        all.stream().filter(setting -> setting.key().equals(key)).forEach(CachedSetting::evict);
    }

    private <T> CachedSetting<T> keep(CachedSetting<T> setting) {
        all.add(setting);
        return setting;
    }
}
