package com.javaboard.service.settings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * A setting with one decimal place (2.5), the counterpart of {@link NumberSetting}: key, default and allowed range
 * written once. {@link #definition} seeds and checks it, {@link SettingCache#decimal} reads it.
 */
public record DecimalSetting(String key, BigDecimal defaultValue, BigDecimal min, BigDecimal max) {

    /** The value type of such a setting: screens show a number box in steps of 0.1. */
    public static final String TYPE = "DECIMAL";

    private static final int PLACES = 1;

    public DecimalSetting(String key, String defaultValue, int min, int max) {
        this(key, new BigDecimal(defaultValue), BigDecimal.valueOf(min), BigDecimal.valueOf(max));
    }

    public DecimalSetting {
        if (min.compareTo(max) > 0 || defaultValue.compareTo(min) < 0 || defaultValue.compareTo(max) > 0) {
            throw new IllegalArgumentException("The default of " + key + " is outside its range");
        }
    }

    /**
     * The settings screen's declaration: saving a value outside the range, or with more than one decimal place, fails
     * with {@code invalidMessage}. Stored without needless zeros (2.0 as 2).
     */
    public SiteSettingDefinition definition(String description, String invalidMessage) {
        return new SiteSettingDefinition(key, TYPE, defaultValue.toPlainString(), description,
                value -> parse(value).filter(number -> number.scale() <= PLACES && number.compareTo(min) >= 0
                        && number.compareTo(max) <= 0).map(BigDecimal::toPlainString), invalidMessage);
    }

    /** A stored value for use: missing or not a number gives the default, outside the range is clamped. */
    public BigDecimal read(String value) {
        return parse(value).map(number -> number.max(min).min(max)).map(number -> plain(number.setScale(PLACES, RoundingMode.DOWN)))
                .orElse(defaultValue);
    }

    private static Optional<BigDecimal> parse(String value) {
        var text = value == null ? "" : value.strip();
        // Plain digits only: no exponents, whose numbers could be endlessly long.
        if (!text.matches("\\d{1,9}(\\.\\d{1,9})?")) {
            return Optional.empty();
        }
        return Optional.of(plain(new BigDecimal(text)));
    }

    /** Without needless zeros after the point, and never as 1E+1. */
    private static BigDecimal plain(BigDecimal number) {
        var stripped = number.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
