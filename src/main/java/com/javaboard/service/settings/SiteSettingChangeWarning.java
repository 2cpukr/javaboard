package com.javaboard.service.settings;

import java.util.Optional;

/**
 * Implemented by beans that warn administrators about what a new value of a system setting would do (e.g. turning
 * off an SNS login leaves members who sign in only with it unable to sign in). Unlike {@link SiteSettingChangeCheck}
 * it never refuses: the settings dialog shows the warning while the value is chosen, and saving still works.
 * {@link SiteSettingWarnings} asks every implementation with the value in its standard form; return empty when there
 * is nothing to say. Site repositories add one by declaring a bean.
 */
public interface SiteSettingChangeWarning {

    Optional<String> warning(String key, String value);
}
