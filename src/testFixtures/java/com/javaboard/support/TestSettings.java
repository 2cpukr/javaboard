package com.javaboard.support;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Site settings a test class changes, put back after it ({@link WebIntegrationTest#siteSettings()}, restored after
 * the class): classes with the same configuration share the database, so a setting left changed would move the next
 * class's results. Writes through the repository rather than SQL, like the admin screens (design review 08 R10).
 * The test configuration reads settings without a cache ({@code javaboard.settings.cache-ttl: 0s}).
 */
public class TestSettings {

    private final SiteSettingRepository settings;
    /** The value before the first change, by key; empty: there was no row. */
    private final Map<String, Optional<String>> before = new LinkedHashMap<>();

    public TestSettings(SiteSettingRepository settings) {
        this.settings = settings;
    }

    /** Sets a setting the site defines (its row exists) until the test class ends. */
    public void set(String key, Object value) {
        var setting = settings.findById(key);
        assertThat(setting).as("setting " + key).isPresent();
        before.putIfAbsent(key, Optional.of(setting.get().getSettingValue()));
        setting.get().setSettingValue(String.valueOf(value));
        settings.saveAndFlush(setting.get());
    }

    /** Sets a setting that may have no row yet (a site extension's or an optional one), adding it. */
    public void put(String key, Object value) {
        var setting = settings.findById(key);
        before.putIfAbsent(key, setting.map(SiteSetting::getSettingValue));
        var row = setting.orElseGet(() -> new SiteSetting(key, String.valueOf(value), "STRING", null));
        row.setSettingValue(String.valueOf(value));
        settings.saveAndFlush(row);
    }

    /** Puts back every setting changed since the last restore. */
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
        });
        before.clear();
    }
}
