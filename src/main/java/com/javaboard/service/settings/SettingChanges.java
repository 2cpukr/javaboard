package com.javaboard.service.settings;

import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import org.springframework.stereotype.Component;

/**
 * Saves the values of a feature's own settings screen (bot block, Turnstile, attendance) through
 * {@link SiteSettingService}, so each is validated, audited as {@code SITE_SETTING_UPDATE} with its key (never the
 * value) and empties the caches. Runs inside the caller's transaction.
 */
@Component
public class SettingChanges {

    private final SiteSettingService siteSettings;

    public SettingChanges(SiteSettingService siteSettings) {
        this.siteSettings = siteSettings;
    }

    /** Saves the value only when it differs from the current one. */
    public void saveIfChanged(String key, String current, String value) {
        if (!value.equals(current)) {
            save(key, value);
        }
    }

    public void save(String key, String value) {
        siteSettings.updateSetting(new SiteSettingUpdateRequest(key, value));
    }
}
