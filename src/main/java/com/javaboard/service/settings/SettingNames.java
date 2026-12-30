package com.javaboard.service.settings;

import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The short names of the settings on the settings screen, with the title each stands under and what its number counts: every
 * {@code setting-names/*.txt} on the class path ({@code core.txt} says how one is written; a site adds a file of its own).
 */
@Component
public class SettingNames {

    /** @param under the switch without which the setting does nothing, or {@code null} */
    public record Name(String title, String name, String unit, String under) {

        private static final String LINES = "lines";

        /** Whether the value is written on several lines. */
        public boolean lines() {
            return LINES.equals(unit);
        }
    }

    private final Map<String, Name> names;

    public SettingNames() {
        this(filesOnClassPath());
    }

    SettingNames(String text) {
        this.names = Map.copyOf(parse(text));
    }

    public Optional<Name> of(String key) {
        return Optional.ofNullable(names.get(key));
    }

    /** The keys that have a name. */
    public java.util.Set<String> keys() {
        return names.keySet();
    }

    private static String filesOnClassPath() {
        var text = new StringBuilder();
        try {
            for (var file : new PathMatchingResourcePatternResolver().getResources("classpath*:setting-names/*.txt")) {
                text.append(file.getContentAsString(StandardCharsets.UTF_8)).append("\n[]\n");
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return text.toString();
    }

    private static Map<String, Name> parse(String text) {
        var found = new HashMap<String, Name>();
        var title = "";
        String switched = null;
        for (var line : text.lines().map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#")).toList()) {
            if (line.startsWith("[")) {
                title = line.substring(1, line.length() - 1);
                switched = null;
                continue;
            }
            boolean under = line.startsWith("> ");
            var parts = (under ? line.substring(2) : line).split(" = ", 2);
            if (parts.length < 2 || under && switched == null) {
                throw new IllegalStateException("Not a setting's name: " + line);
            }
            var words = parts[1].split(" \\| ", 2);
            if (found.put(parts[0], new Name(title, words[0], words.length > 1 ? words[1] : "", under ? switched : null)) != null) {
                throw new IllegalStateException("Setting named twice: " + parts[0]);
            }
            if (!under) {
                switched = parts[0];
            }
        }
        return found;
    }
}
