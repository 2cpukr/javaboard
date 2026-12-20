package com.javaboard.service.wordfilter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds the first banned word in a text, comparing as {@link WordFilterText#normalize} does. Allowed words are taken
 * out of the text first, so a banned word inside one of them does not count.
 */
record WordMatcher(List<Entry> banned, List<String> allowed) {

    static final WordMatcher EMPTY = new WordMatcher(List.of(), List.of());

    /** A banned word as the administrator wrote it, and its compared form. */
    record Entry(String word, String normalized) {
    }

    static WordMatcher of(List<String> bannedWords, List<String> allowedWords) {
        return new WordMatcher(bannedWords.stream().map(word -> new Entry(word, WordFilterText.normalize(word))).toList(),
                allowedWords.stream().map(WordFilterText::normalize).toList());
    }

    /** The banned word the text contains, as the administrator wrote it. */
    Optional<String> find(String text) {
        if (banned.isEmpty() || text == null || text.isBlank()) {
            return Optional.empty();
        }
        var compared = WordFilterText.normalize(text);
        for (var exception : allowed) {
            // Blanked out with a character normalize() never keeps, so nothing can match across it.
            compared = compared.replace(exception, " ".repeat(exception.length()));
        }
        for (var entry : banned) {
            if (compared.contains(entry.normalized())) {
                return Optional.of(entry.word());
            }
        }
        return Optional.empty();
    }

    /** A banned word found in a text, and the piece of the text around it. */
    record Located(String word, WordExcerpt excerpt) {
    }

    /**
     * Like {@link #find}, with where the word is in the text. Each character is compared on its own here (so the word
     * can be mapped back to the text as written); when that does not place it, the excerpt is the text's start.
     */
    Optional<Located> locate(String text) {
        return find(text).map(word -> new Located(word, excerpt(text, WordFilterText.normalize(word))));
    }

    private WordExcerpt excerpt(String text, String normalizedWord) {
        var compared = new StringBuilder();
        var starts = new ArrayList<Integer>();
        var ends = new ArrayList<Integer>();
        for (var index = 0; index < text.length(); ) {
            var next = text.offsetByCodePoints(index, 1);
            var part = WordFilterText.normalize(text.substring(index, next));
            for (var i = 0; i < part.length(); i++) {
                compared.append(part.charAt(i));
                starts.add(index);
                ends.add(next);
            }
            index = next;
        }
        var blanked = compared.toString();
        for (var exception : allowed) {
            blanked = blanked.replace(exception, " ".repeat(exception.length()));
        }
        var at = blanked.indexOf(normalizedWord);
        if (at < 0 || normalizedWord.isEmpty()) {
            return WordExcerpt.start(text);
        }
        return WordExcerpt.around(text, starts.get(at), ends.get(at + normalizedWord.length() - 1));
    }
}
