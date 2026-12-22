package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.stereotype.Component;

/**
 * Where the settings screen shows a setting: {@code /admin/settings#tab-<group id>}, its group's tab already open
 * (common-ui/tabs.js; {@code #tab-none} for 미분류). For other admin screens that send the administrator there.
 */
@Component
public class SettingLinks {

    private final SiteSettingRepository repository;

    public SettingLinks(SiteSettingRepository repository) {
        this.repository = repository;
    }

    /** The part after the screen's address: {@code #tab-<group id>}, empty when the setting is not stored. */
    public String tab(String key) {
        return repository.findById(key)
                .map(SettingLinks::tabOf).orElse("");
    }

    static String tabOf(SiteSetting setting) {
        return "#tab-" + (setting.getGroupId() == null ? "none" : setting.getGroupId());
    }
}
