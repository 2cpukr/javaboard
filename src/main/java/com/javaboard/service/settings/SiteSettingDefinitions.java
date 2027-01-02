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
     * them afterwards. What is only changed on the feature's own screen starts in {@link SettingGroups#ELSEWHERE} instead.
     */
    default String settingGroup() {
        return "기타";
    }

    /** The group {@code key}, one of {@link #siteSettings()}, starts in: {@link #settingGroup()} unless the owner says otherwise. */
    default String settingGroup(String key) {
        return settingGroup();
    }

    /**
     * The keys of {@link #settingGroup()} in the order they start on the settings screen, instead of key order. One
     * owner lists the whole group, also the settings other owners put in it; a key it leaves out starts after them.
     * Only the starting order: administrators may move them, and moved ones stay where they are.
     */
    default List<String> startingOrder() {
        return List.of();
    }

    /**
     * Whether only super administrators see and change {@code key}, one of {@link #siteSettings()}: by default every
     * setting whose {@link #settingGroup(String)} is in {@link SettingGroups#SUPER_ADMIN_ONLY}, wherever administrators move it later.
     * An owner of another group names its own.
     */
    default boolean superAdminOnly(String key) {
        return SettingGroups.SUPER_ADMIN_ONLY.contains(settingGroup(key));
    }

    /**
     * Whether {@code key}, one of {@link #siteSettings()}, is in the file the settings are downloaded to and put back
     * from ({@link SettingValuesFile}). An owner whose value is changed only by steps of its own (a policy's versions)
     * keeps it out. Secrets never are.
     */
    default boolean inFile(String key) {
        return true;
    }

    /**
     * The admin screen where these settings are changed (e.g. {@code /admin/editor}), or {@code null} when only the
     * settings screen changes them; its "수정" then opens that screen.
     */
    default String settingsPage() {
        return null;
    }
}
