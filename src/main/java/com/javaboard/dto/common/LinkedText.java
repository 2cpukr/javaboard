package com.javaboard.dto.common;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Plain text cut into pieces so pages can show its web addresses as links without writing HTML: each piece is text,
 * and an {@code http(s)://} address also carries it as {@code href}. Templates print {@code text} (escaped) and wrap
 * pieces with {@code href} in a link (fragments/linked-text.html); scripts do the same with text nodes.
 *
 * <p>What the sentence goes on with is not the address's: punctuation right after it (a closing bracket, full stop,
 * comma...) except a bracket closing one opened in it ({@code /wiki/Xeon_(brand)}), and Korean right after one of its
 * letters, digits or brackets ({@code /a.html을}, {@code /a.html(참고)}; {@code /wiki/제온} is kept).
 */
public final class LinkedText {

    /**
     * One piece: {@code href} is {@code null} for plain text. {@code box} is HTML the site wrote to show in place of a
     * link, {@code null} for none ({@code LinkBoxes}).
     */
    public record Part(String text, String href, @JsonIgnore String box) {

        public Part(String text, String href) {
            this(text, href, null);
        }
    }

    // The possessive "++" keeps a very long address linear and off the stack.
    private static final Pattern ADDRESS = Pattern.compile(
            "https?://(?:[^\\s<>\"'`\\p{IsHangul}]|(?<![A-Za-z0-9()])\\p{IsHangul})++", Pattern.CASE_INSENSITIVE);
    private static final String TRAILING = ".,;:!?([{)]}'\"…·";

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
            int end = withoutPunctuation(text, matcher.start(), matcher.end());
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

    /** Where the address from {@code start} ends once the punctuation after it is left to the sentence. */
    private static int withoutPunctuation(String text, int start, int end) {
        int open = 0;
        for (int i = start; i < end; i++) {
            open += bracket(text.charAt(i));
        }
        while (end > start && TRAILING.indexOf(text.charAt(end - 1)) >= 0 && !(text.charAt(end - 1) == ')' && open >= 0)) {
            end--;
            open -= bracket(text.charAt(end));
        }
        return end;
    }

    private static int bracket(char c) {
        return c == '(' ? 1 : c == ')' ? -1 : 0;
    }
}
