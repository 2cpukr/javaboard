package com.javaboard.service.common;

import java.util.Map;

/** Fills placeholders such as {@code {아이디}} in a text an administrator wrote (mail and notice templates). */
public final class Placeholders {

    private Placeholders() {
    }

    /**
     * {@code template} with each placeholder (a key of {@code values}) replaced by its value, left to right in one
     * pass, so nothing in a value is taken for a placeholder.
     */
    public static String fill(String template, Map<String, String> values) {
        var text = new StringBuilder();
        int at = 0;
        while (at < template.length()) {
            int found = -1;
            String placeholder = null;
            for (var candidate : values.keySet()) {
                int index = template.indexOf(candidate, at);
                if (index >= 0 && (found < 0 || index < found)) {
                    found = index;
                    placeholder = candidate;
                }
            }
            if (placeholder == null) {
                break;
            }
            text.append(template, at, found).append(values.get(placeholder));
            at = found + placeholder.length();
        }
        return text.append(template, at, template.length()).toString();
    }
}
