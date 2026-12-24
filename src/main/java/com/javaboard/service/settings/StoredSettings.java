package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The stored value of a setting, read now (no cache) — for a scheduled job or an admin screen that must see the value
 * just saved. Other features read settings only through here or {@link SettingCache}, never the repository
 * ({@code ModuleBoundaryTest}).
 */
@Component
public class StoredSettings {

    private final SiteSettingRepository repository;

    public StoredSettings(SiteSettingRepository repository) {
        this.repository = repository;
    }

    /** The stored value, empty when the setting was never saved. */
    @Transactional(readOnly = true)
    public Optional<String> value(String key) {
        return repository.findById(key).map(SiteSetting::getSettingValue);
    }

    /** A whole number as stored now, read like {@link NumberSetting#read}; its default when it was never saved. */
    @Transactional(readOnly = true)
    public int number(NumberSetting setting) {
        return setting.read(value(setting.key()).orElse(null));
    }

    /** These settings as stored (value and when it was saved) in one query, by key; one never saved is left out. */
    @Transactional(readOnly = true)
    public Map<String, SiteSetting> rows(Collection<String> keys) {
        return repository.findAllById(keys).stream()
                .collect(Collectors.toMap(SiteSetting::getSettingKey, setting -> setting));
    }

    /** The stored values of these settings in one query, by key; a setting never saved is left out. */
    @Transactional(readOnly = true)
    public Map<String, String> values(Collection<String> keys) {
        return repository.findAllById(keys).stream()
                .filter(setting -> setting.getSettingValue() != null)
                .collect(Collectors.toMap(SiteSetting::getSettingKey, SiteSetting::getSettingValue));
    }
}
