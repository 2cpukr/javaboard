package com.javaboard.service.mcp.tool;

import com.javaboard.dto.search.Highlight;

import java.util.List;

/** Text as the tools hand it to AI apps: highlights joined, long text cut where the administrators chose. */
final class McpTexts {

    private McpTexts() {
    }

    static String joined(List<Highlight> parts) {
        var text = new StringBuilder();
        parts.forEach(part -> text.append(part.text()));
        return text.toString();
    }

    /** At most {@code max} characters (a cut surrogate pair is dropped). */
    static String cut(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max;
        return text.substring(0, end);
    }

    /**
     * Part {@code part} (from 1) of the text cut into pieces of at most {@code max} characters (never between the two
     * halves of a surrogate pair), with how many parts there are; an empty part past the end.
     */
    static Part part(String text, int max, int part) {
        var value = text == null ? "" : text;
        int start = 0;
        int count = 0;
        String found = "";
        while (count == 0 || start < value.length()) {
            int end = Math.min(value.length(), start + max);
            if (end < value.length() && Character.isHighSurrogate(value.charAt(end - 1))) {
                end--;
            }
            count++;
            if (count == part) {
                found = value.substring(start, end);
            }
            start = end;
        }
        return new Part(found, count);
    }

    record Part(String text, int parts) {
    }
}
