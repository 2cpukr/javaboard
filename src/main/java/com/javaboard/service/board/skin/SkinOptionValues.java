package com.javaboard.service.board.skin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * A board's values of its skin's settings ({@link SkinOption}), stored in {@code boards.skin_options} as
 * {@code name=value} lines. Values of other skins, unknown names and values out of range are left out, so a setting
 * the board never got (or lost) reads as its default.
 */
public final class SkinOptionValues {

    private final Map<String, Long> values;

    private SkinOptionValues(Map<String, Long> values) {
        this.values = values;
    }

    /** The stored text read against the declared options. */
    public static SkinOptionValues read(List<SkinOption> options, String stored) {
        var saved = new LinkedHashMap<String, String>();
        if (stored != null) {
            for (var line : stored.split("\n")) {
                int equals = line.indexOf('=');
                if (equals > 0) {
                    saved.put(line.substring(0, equals).strip(), line.substring(equals + 1).strip());
                }
            }
        }
        var values = new LinkedHashMap<String, Long>();
        for (var option : options) {
            values.put(option.name(), parse(saved.get(option.name())).filter(option::allows).orElse(option.defaultValue()));
        }
        return new SkinOptionValues(values);
    }

    /** The text to store for the values (already checked), in declaration order. */
    public static String text(Map<String, Long> values) {
        return values.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("\n"));
    }

    /** The value of a declared option. */
    public long number(String name) {
        var value = values.get(name);
        if (value == null) {
            throw new IllegalArgumentException("No skin option " + name);
        }
        return value;
    }

    private static Optional<Long> parse(String text) {
        try {
            return text == null ? Optional.empty() : Optional.of(Long.parseLong(text));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
