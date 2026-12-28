package com.javaboard.service.search;

import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.search.Highlight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Marks the searched words in a title and cuts a snippet of the text around the first one (ignoring case). */
final class SearchHighlighter {

    static final int SNIPPET_LENGTH = 160;
    private static final int BEFORE = 40;
    /** What {@code \s} matches. */
    private static final String WHITE_SPACE = " \t\n\u000B\f\r";

    private SearchHighlighter() {
    }

    /** The text in pieces, the searched words marked (longer words first where they overlap). */
    static List<Highlight> parts(String text, SearchWords words) {
        var sorted = longestFirst(words);
        var parts = new ArrayList<Highlight>();
        var plain = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            var word = wordAt(text, i, sorted);
            if (word == null) {
                plain.append(text.charAt(i++));
                continue;
            }
            if (!plain.isEmpty()) {
                parts.add(new Highlight(plain.toString(), false));
                plain.setLength(0);
            }
            parts.add(new Highlight(text.substring(i, i + word.length()), true));
            i += word.length();
        }
        if (!plain.isEmpty()) {
            parts.add(new Highlight(plain.toString(), false));
        }
        return List.copyOf(parts);
    }

    /** Whether any word is in the text. */
    static boolean contains(String text, SearchWords words) {
        return placeOf(text, words) >= 0;
    }

    /**
     * About {@value #SNIPPET_LENGTH} characters of the text on one line, starting a little before the longest searched word
     * in it (from the start when none is), with "…" where it was cut; words marked.
     */
    static List<Highlight> snippet(String text, SearchWords words) {
        var line = text.replaceAll("\\s+", " ").strip();
        int first = placeOf(line, words);
        int start = first <= BEFORE ? 0 : first - BEFORE;
        int end = Math.min(line.length(), start + SNIPPET_LENGTH);
        var cut = (start > 0 ? "…" : "") + line.substring(start, end) + (end < line.length() ? "…" : "");
        return parts(cut, words);
    }

    /**
     * {@link #snippet} of a text that has none of the words (they are only in the title or a comment): its start, without
     * looking through the rest again. A word has no space in it, so putting the text on one line cannot make one appear.
     */
    static List<Highlight> beginning(String text) {
        var stripped = text.strip();
        var line = new StringBuilder();
        boolean space = false;
        for (int i = 0; i < stripped.length() && line.length() <= SNIPPET_LENGTH; i++) {
            char letter = stripped.charAt(i);
            if (WHITE_SPACE.indexOf(letter) >= 0) {
                space = true;
                continue;
            }
            if (space) {
                line.append(' ');
                space = false;
            }
            line.append(letter);
        }
        if (line.length() > SNIPPET_LENGTH) {
            line.setLength(SNIPPET_LENGTH);
            line.append('…');
        }
        return line.isEmpty() ? List.of() : List.of(new Highlight(line.toString(), false));
    }

    /** Where the longest of the words that are in the text is ("8" of "ESXi 8" is in many a date); -1 when none is. */
    private static int placeOf(String text, SearchWords words) {
        for (var word : longestFirst(words)) {
            for (int i = 0; i <= text.length() - word.length(); i++) {
                if (text.regionMatches(true, i, word, 0, word.length())) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static List<String> longestFirst(SearchWords words) {
        return words.words().stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
    }

    private static String wordAt(String text, int index, List<String> words) {
        for (var word : words) {
            if (text.regionMatches(true, index, word, 0, word.length())) {
                return word;
            }
        }
        return null;
    }
}
