package com.javaboard.service.wordfilter;

/** A short piece of a text around a banned word: the text before it, the word as written, and the text after it. */
public record WordExcerpt(String before, String found, String after) {

    /** Characters kept on each side of the word. */
    static final int AROUND = 30;

    /** The start of the text when the word cannot be placed in it. */
    static WordExcerpt start(String text) {
        var flat = flatten(text);
        return new WordExcerpt("", "", flat.length() > AROUND * 2 ? flat.substring(0, AROUND * 2) + "…" : flat);
    }

    /** The excerpt around {@code text[from, to)}. */
    static WordExcerpt around(String text, int from, int to) {
        var start = Math.max(0, from - AROUND);
        var end = Math.min(text.length(), to + AROUND);
        if (start > 0 && Character.isLowSurrogate(text.charAt(start))) {
            start--;
        }
        if (end < text.length() && Character.isLowSurrogate(text.charAt(end))) {
            end++;
        }
        return new WordExcerpt((start > 0 ? "…" : "") + flatten(text.substring(start, from)), flatten(text.substring(from, to)),
                flatten(text.substring(to, end)) + (end < text.length() ? "…" : ""));
    }

    private static String flatten(String text) {
        return text.replaceAll("\\s+", " ");
    }
}
