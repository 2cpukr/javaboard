package com.javaboard.service.settings;

/**
 * A whole-number setting's key, default and allowed range, written once: {@link #definition} seeds and checks it,
 * {@link SettingCache#number} reads it.
 */
public record NumberSetting(String key, int defaultValue, int min, int max) {

    public NumberSetting {
        if (min > max || defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException("The default of " + key + " is outside its range");
        }
    }

    /** The settings screen's declaration: saving a value outside the range fails with {@code invalidMessage}. */
    public SiteSettingDefinition definition(String description, String invalidMessage) {
        return SiteSettingDefinition.number(key, defaultValue, min, max, description, invalidMessage);
    }

    /** A stored value for use: missing or non-numeric gives the default, outside the range is clamped. */
    public int read(String value) {
        try {
            return (int) Math.clamp(Long.parseLong(value == null ? "" : value.strip()), min, max);
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }
}
