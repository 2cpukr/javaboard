package com.javaboard.service.settings;

import com.javaboard.service.common.NameFiles;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The short names of the settings on the settings screen, with the title each stands under and what its number counts: every
 * {@code setting-names/*.txt} on the class path ({@code core.txt} says how one is written; a site adds a file of its own).
 */
@Component
public class SettingNames {

    /** The setting {@code key} holds {@code value}: only then does another one, or all under a title, do something. */
    public record When(String key, String value) {
    }

    /**
     * @param under     the switch without which the setting does nothing, or {@code null}
     * @param upTo      the setting that is the other end of this one's range, on the same row, or {@code null}
     * @param when      when the setting does something, or {@code null}: always
     * @param titleWhen the same for all that stands under its title
     */
    public record Name(String title, String name, String unit, String under, String upTo, When when, When titleWhen) {

        private static final String LINES = "lines";
        private static final int FEWEST = 2;

        /** Whether the value is written on several lines. */
        public boolean lines() {
            return unit.equals(LINES) || unit.startsWith(LINES + " ");
        }

        /** How many lines its box shows at least: the number after "lines", for what is pasted whole. */
        public int fewestLines() {
            return lines() && unit.length() > LINES.length() ? Integer.parseInt(unit.substring(LINES.length() + 1)) : FEWEST;
        }
    }

    private final Map<String, Name> names;
    private final List<String> order;

    public SettingNames() {
        this(NameFiles.read("setting-names"));
    }

    SettingNames(String text) {
        this.names = Collections.unmodifiableMap(parse(text));
        this.order = List.copyOf(names.keySet());
    }

    public Optional<Name> of(String key) {
        return Optional.ofNullable(names.get(key));
    }

    /** The keys that have a name. */
    public java.util.Set<String> keys() {
        return names.keySet();
    }

    /** The settings as they are written in the files, the ones without a name last. */
    public Comparator<String> order() {
        return Comparator.comparingInt(key -> names.containsKey(key) ? order.indexOf(key) : order.size());
    }

    private static When when(String[] parts) {
        if (parts.length < 2) {
            return null;
        }
        var condition = parts[1].split(" = ", 2);
        return new When(condition[0], condition[1]);
    }

    private static Map<String, Name> parse(String text) {
        var found = new LinkedHashMap<String, Name>();
        var title = "";
        When titleWhen = null;
        String switched = null;
        for (var line : NameFiles.lines(text)) {
            var part = NameFiles.part(line);
            if (part != null) {
                var titled = part.split(" \\? ", 2);
                title = titled[0];
                titleWhen = when(titled);
                switched = null;
                continue;
            }
            boolean under = line.startsWith("> ");
            var said = (under ? line.substring(2) : line).split(" \\? ", 2);
            var parts = said[0].split(" = ", 2);
            if (parts.length < 2 || under && switched == null) {
                throw new IllegalStateException("Not a setting's name: " + line);
            }
            var words = parts[1].split(" \\| ", 2);
            var unit = words.length > 1 ? words[1] : "";
            var ends = parts[0].split(" ~ ", 2);
            var upTo = ends.length > 1 ? ends[1] : null;
            add(found, ends[0], new Name(title, words[0], unit, under ? switched : null, upTo, when(said), titleWhen));
            if (upTo != null) {
                add(found, upTo, new Name(title, words[0] + " 최대", unit, under ? switched : null, null, when(said), titleWhen));
            }
            if (!under) {
                switched = ends[0];
            }
        }
        return found;
    }

    private static void add(Map<String, Name> found, String key, Name name) {
        if (found.put(key, name) != null) {
            throw new IllegalStateException("Setting named twice: " + key);
        }
    }
}
