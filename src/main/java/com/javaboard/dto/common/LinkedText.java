package com.javaboard.dto.common;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Plain text cut into pieces so pages can show its web addresses as links without writing HTML: each piece is text,
 * and an {@code http(s)://} address also carries it as {@code href}. Templates print {@code text} (escaped) and wrap
 * pieces with {@code href} in a link; scripts do the same with text nodes. Punctuation right after an address (a
 * closing bracket, full stop, comma...) is kept as text.
 */
public final class LinkedText {

    /** One piece: {@code href} is {@code null} for plain text. */
    public record Part(String text, String href) {
    }

    private static final Pattern ADDRESS = Pattern.compile("https?://[^\\s<>\"'`]+", Pattern.CASE_INSENSITIVE);
    private static final String TRAILING = ".,;:!?)]}'\"…·";

    private LinkedText() {
    }

    public static List<Part> of(String text) {
        var parts = new ArrayList<Part>();
        if (text == null || text.isEmpty()) {
            return parts;
        }
        var matcher = ADDRESS.matcher(text);
        int from = 0;
        while (matcher.find()) {
            int end = matcher.end();
            while (end > matcher.start() && TRAILING.indexOf(text.charAt(end - 1)) >= 0) {
                end--;
            }
            var address = text.substring(matcher.start(), end);
            if (address.length() <= "https://".length()) {
                continue;
            }
            if (matcher.start() > from) {
                parts.add(new Part(text.substring(from, matcher.start()), null));
            }
            parts.add(new Part(address, address));
            from = end;
        }
        if (from < text.length()) {
            parts.add(new Part(text.substring(from), null));
        }
        return parts;
    }
}
