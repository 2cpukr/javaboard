package com.javaboard.service.settings;

import java.util.List;

/**
 * Implemented by beans that own settings. {@link SiteSettingRegistry} collects every implementation, so a new
 * setting is added by declaring it here, without changing the settings service or the seed loader.
 */
public interface SiteSettingDefinitions {

    List<SiteSettingDefinition> siteSettings();

    /**
     * The settings screen group these settings start in (made when missing); administrators may rename and regroup
     * them afterwards.
     */
    default String settingGroup() {
        return "기타";
    }

    /**
     * Whether these settings start on the settings screen in the order {@link #siteSettings} lists them, instead of key
     * order. Only the starting order: administrators may move them, and moved ones stay where they are.
     */
    default boolean startsInListedOrder() {
        return false;
    }

    /**
     * The admin screen where these settings are changed (e.g. {@code /admin/editor}), or {@code null} when only the
     * settings screen changes them; its "수정" then opens that screen.
     */
    default String settingsPage() {
        return null;
    }
}
