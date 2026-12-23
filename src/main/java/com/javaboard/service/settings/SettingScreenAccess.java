package com.javaboard.service.settings;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.security.menu.AdminMenuAccess;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Who may see and change a setting on the site settings screen: a setting that is changed on another admin screen
 * ({@link SiteSettingDefinitions#settingsPage()}: the mail server, the word lists) is listed only for administrators
 * who may open that screen's menu (READ) and changed only with its MANAGE, so the settings menu alone never opens what
 * that menu keeps closed. The ones only super administrators decide ({@link SiteSettingDefinitions#superAdminOnly})
 * are neither listed for nor changed by anyone else, whatever menus they have.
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
        return mayDecide(key) && registry.page(key).map(page -> menus.canRead(menuOf(page))).orElse(true);
    }

    /** Refuses (403) a setting only super administrators change, or one of a screen the administrator may not change. */
    public void requireChange(String key) {
        if (!mayDecide(key)) {
            throw new AccessDeniedException("Only super administrators change setting " + key);
        }
        registry.page(key).ifPresent(page -> menus.require(menuOf(page), AclPermission.MANAGE));
    }

    private boolean mayDecide(String key) {
        if (!registry.superAdminOnly(key)) {
            return true;
        }
        var signedIn = SecurityContextHolder.getContext().getAuthentication();
        return signedIn != null && AdminMenuAccess.isSuperAdmin(signedIn);
    }

    /** The menu of an admin address: {@code /admin/settings#site-icon} is {@code settings}. */
    public static String menuOf(String page) {
        return page.substring(ADMIN.length()).split("[/?#]", 2)[0];
    }
}
