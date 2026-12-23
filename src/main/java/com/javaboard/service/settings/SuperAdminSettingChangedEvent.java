package com.javaboard.service.settings;

/**
 * Published by {@link SiteSettingService}, inside the saving transaction, when a setting only super administrators change
 * ({@link SiteSettingDefinitions#superAdminOnly}) gets another value, whichever screen saved it. The values of a
 * {@link SiteSettingDefinition#SECRET} setting are left out.
 */
public record SuperAdminSettingChangedEvent(SiteSettingDefinition definition, String before, String after) {

    static SuperAdminSettingChangedEvent of(SiteSettingDefinition definition, String before, String after) {
        return definition.isSecret() ? new SuperAdminSettingChangedEvent(definition, null, null)
                : new SuperAdminSettingChangedEvent(definition, before, after);
    }
}
