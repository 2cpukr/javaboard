package com.javaboard.service.settings;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.security.menu.AdminMenuAccess;
import org.springframework.stereotype.Component;

/**
 * Who may see and change a setting on the site settings screen: a setting that is changed on another admin screen
 * ({@link SiteSettingDefinitions#settingsPage()}: the mail server, the word lists) is listed only for administrators
 * who may open that screen's menu (READ) and changed only with its MANAGE, so the settings menu alone never opens what
 * that menu keeps closed.
 */
@Component
public class SettingScreenAccess {

    private static final String ADMIN = "/admin/";

    private final SiteSettingRegistry registry;
    private final AdminMenuAccess menus;

    public SettingScreenAccess(SiteSettingRegistry registry, AdminMenuAccess menus) {
        this.registry = registry;
        this.menus = menus;
    }

    /** Whether the signed-in administrator may see the setting's value. */
    public boolean canSee(String key) {
        return registry.page(key).map(page -> menus.canRead(menuOf(page))).orElse(true);
    }

    /** Refuses (403) when the setting belongs to a screen the signed-in administrator may not change. */
    public void requireChange(String key) {
        registry.page(key).ifPresent(page -> menus.require(menuOf(page), AclPermission.MANAGE));
    }

    /** The menu of an admin address: {@code /admin/settings#site-icon} is {@code settings}. */
    public static String menuOf(String page) {
        return page.substring(ADMIN.length()).split("[/?#]", 2)[0];
    }
}
