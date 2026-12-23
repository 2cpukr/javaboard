package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.security.menu.AdminMenuAccess;
import org.springframework.stereotype.Component;

/**
 * Where the settings screen shows a setting: {@code /admin/settings#tab-<group id>}, its group's tab already open
 * (common-ui/tabs.js; {@code #tab-none} for 미분류). For other admin screens that send the administrator there.
 */
@Component
public class SettingLinks {

    private static final String MENU = "settings";

    private final SiteSettingRepository repository;
    private final SettingScreenAccess screens;
    private final AdminMenuAccess menus;

    public SettingLinks(SiteSettingRepository repository, SettingScreenAccess screens, AdminMenuAccess menus) {
        this.repository = repository;
        this.screens = screens;
        this.menus = menus;
    }

    /**
     * The part after the screen's address: {@code #tab-<group id>}, empty when the setting is not stored; {@code null}
     * (no link) when the signed-in administrator would not find it there ({@link SettingScreenAccess#canSee}).
     */
    public String tab(String key) {
        if (!opens(key)) {
            return null;
        }
        return repository.findById(key)
                .map(SettingLinks::tabOf).orElse("");
    }

    /** Whether the signed-in administrator finds the setting on the settings screen. */
    boolean opens(String key) {
        return menus.canRead(MENU) && screens.canSee(key);
    }

    static String tabOf(SiteSetting setting) {
        return "#tab-" + (setting.getGroupId() == null ? "none" : setting.getGroupId());
    }
}
