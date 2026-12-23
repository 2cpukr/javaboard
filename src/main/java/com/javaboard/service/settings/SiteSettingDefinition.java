package com.javaboard.service.settings;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A setting the application knows: its key, value type, seeded default and description, and how a saved value is
 * checked. {@code normalizer} returns the value to store (e.g. trimmed or in its standard form), or empty when the
 * value is not allowed; saving it then fails with {@code invalidMessage}.
 */
public record SiteSettingDefinition(String key, String valueType, String defaultValue, String description,
                                    Function<String, Optional<String>> normalizer, String invalidMessage,
                                    Supplier<List<Choice>> offered) {

    /** One allowed value of a {@link #choice} setting and its name on the settings screen (radio buttons). */
    public record Choice(String value, String label) {

        /** The value is only a number (an id): screens show the label alone. */
        public boolean named() {
            return !value.isEmpty() && value.chars().allMatch(Character::isDigit);
        }

    }

    /** A setting without fixed choices: the screen shows a text box (or true/false radios for BOOLEAN). */
    public SiteSettingDefinition(String key, String valueType, String defaultValue, String description,
                                 Function<String, Optional<String>> normalizer, String invalidMessage) {
        this(key, valueType, defaultValue, description, normalizer, invalidMessage, List::of);
    }

    /**
     * One of fixed values, picked with radio buttons on the settings screen; stored stripped and in lower case,
     * anything else is refused.
     */
    public static SiteSettingDefinition choice(String key, String defaultValue, String description, List<Choice> choices) {
        var values = choices.stream().map(Choice::value).toList();
        var fixed = List.copyOf(choices);
        return new SiteSettingDefinition(key, "STRING", defaultValue, description,
                value -> Optional.ofNullable(value).map(String::strip).map(String::toLowerCase).filter(values::contains),
                String.join(" 또는 ", values) + " 중에서 고르세요.", () -> fixed);
    }

    /**
     * One of the values {@code offered} at the moment it is shown or saved, picked with radio buttons (what an
     * administrator made, such as the site's collections).
     */
    public static SiteSettingDefinition choiceOf(String key, String defaultValue, String description,
                                                 Supplier<List<Choice>> offered, String invalidMessage) {
        return new SiteSettingDefinition(key, "STRING", defaultValue, description,
                value -> Optional.ofNullable(value).map(String::strip)
                        .filter(picked -> offered.get().stream().anyMatch(choice -> choice.value().equals(picked))),
                invalidMessage, offered);
    }

    /** The values of a {@link #choice} or {@link #choiceOf} setting now; none for any other. */
    public List<Choice> choices() {
        return offered.get();
    }

    /** Free text: any value is stored as given. */
    public static SiteSettingDefinition text(String key, String defaultValue, String description) {
        return new SiteSettingDefinition(key, "STRING", defaultValue, description, Optional::ofNullable, null);
    }

    /** The value type of a setting whose value never leaves the server (e.g. an API secret key). */
    public static final String SECRET = "SECRET";

    /** What screens show for a saved {@link #SECRET} value; saving it back (or nothing) keeps the stored value. */
    public static final String SECRET_MASK = "********";

    /**
     * A secret (an API key): shown only as {@link #SECRET_MASK}, never in audits or responses; saving the mask or an
     * empty value keeps what is stored ({@link SiteSettingService}).
     */
    public static SiteSettingDefinition secret(String key, String description,
                                               Function<String, Optional<String>> normalizer, String invalidMessage) {
        return new SiteSettingDefinition(key, SECRET, "", description, normalizer, invalidMessage);
    }

    public boolean isSecret() {
        return SECRET.equals(valueType);
    }

    /** {@code true} or {@code false}, in any case; stored in lower case. */
    public static SiteSettingDefinition bool(String key, boolean defaultValue, String description) {
        return new SiteSettingDefinition(key, "BOOLEAN", String.valueOf(defaultValue), description,
                value -> Optional.ofNullable(value).map(String::strip).map(String::toLowerCase)
                        .filter(candidate -> candidate.equals("true") || candidate.equals("false")),
                "true 또는 false만 입력할 수 있습니다.");
    }

    /**
     * A whole number from {@code min} to {@code max}, stored without spaces; saving anything else fails with
     * {@code invalidMessage}.
     */
    public static SiteSettingDefinition number(String key, int defaultValue, int min, int max, String description,
                                               String invalidMessage) {
        return new SiteSettingDefinition(key, "NUMBER", String.valueOf(defaultValue), description,
                value -> wholeNumber(value, min, max), invalidMessage);
    }

    /** {@code value} as a whole number from {@code min} to {@code max} in its stored form; empty otherwise. */
    public static Optional<String> wholeNumber(String value, int min, int max) {
        try {
            int number = Integer.parseInt(value == null ? "" : value.strip());
            return number >= min && number <= max ? Optional.of(String.valueOf(number)) : Optional.empty();
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    /**
     * Reads a stored number for use: a missing or non-numeric value gives {@code fallback}, one outside
     * {@code min}..{@code max} is clamped.
     */
    public static int clampedNumber(String value, int min, int max, int fallback) {
        try {
            long number = Long.parseLong(value == null ? "" : value.strip());
            return (int) Math.clamp(number, min, max);
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    public Optional<String> normalize(String value) {
        return normalizer.apply(value);
    }
}
