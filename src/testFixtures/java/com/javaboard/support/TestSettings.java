package com.javaboard.support;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Site settings a test class changes, put back after it ({@link WebIntegrationTest#siteSettings()}, restored after
 * the class): classes with the same configuration share the database, so a setting left changed would move the next
 * class's results. Writes through the repository rather than SQL, like the admin screens (design review 08 R10).
 * The test configuration reads settings without a cache ({@code javaboard.settings.cache-ttl: 0s}); a class that turns
 * it on finds the new value too, because each change empties the copy as a save on the settings screen does.
 */
public class TestSettings {

    private final SiteSettingRepository settings;
    private final SettingCache cache;
    /** The value before the first change, by key; empty: there was no row. */
    private final Map<String, Optional<String>> before = new LinkedHashMap<>();

    public TestSettings(SiteSettingRepository settings, SettingCache cache) {
        this.settings = settings;
        this.cache = cache;
    }

    private void changed(String key) {
        cache.onSaved(new SiteSettingChangedEvent(key));
    }

    /** Sets a setting the site defines (its row exists) until the test class ends. */
    public void set(String key, Object value) {
        var setting = settings.findById(key);
        assertThat(setting).as("setting " + key).isPresent();
        before.putIfAbsent(key, Optional.of(setting.get().getSettingValue()));
        setting.get().setSettingValue(String.valueOf(value));
        settings.saveAndFlush(setting.get());
        changed(key);
    }

    /** Sets a setting that may have no row yet (a site extension's or an optional one), adding it. */
    public void put(String key, Object value) {
        var setting = settings.findById(key);
        before.putIfAbsent(key, setting.map(SiteSetting::getSettingValue));
        var row = setting.orElseGet(() -> new SiteSetting(key, String.valueOf(value), "STRING", null));
        row.setSettingValue(String.valueOf(value));
        settings.saveAndFlush(row);
        changed(key);
    }

    /**
     * Remembers settings as they are now without changing them, for a class that saves them through an admin screen or
     * its API: call it before the first save.
     */
    public void keep(String... keys) {
        for (var key : keys) {
            before.putIfAbsent(key, settings.findById(key).map(SiteSetting::getSettingValue));
        }
    }

    /** Puts back every setting changed or kept since the last restore. */
    public void restore() {
        before.forEach((key, value) -> {
            if (value.isPresent()) {
                settings.findById(key).ifPresent(setting -> {
                    setting.setSettingValue(value.get());
                    settings.saveAndFlush(setting);
                });
            } else {
                settings.deleteById(key);
            }
            changed(key);
        });
        before.clear();
    }
}
