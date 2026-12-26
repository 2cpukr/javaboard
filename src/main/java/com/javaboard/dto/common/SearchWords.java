package com.javaboard.dto.common;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The words of a search, each looked for on its own (a result has every word somewhere): split on spaces, lower case,
 * repeats dropped, at most {@value #MAX_WORDS}.
 */
public record SearchWords(List<String> words) {

    public static final int MAX_WORDS = 5;

    public SearchWords {
        words = List.copyOf(words);
    }

    public static SearchWords of(String query) {
        if (query == null || query.isBlank()) {
            return new SearchWords(List.of());
        }
        return new SearchWords(Arrays.stream(query.strip().split("\\s+")).map(word -> word.toLowerCase(Locale.ROOT))
                .distinct().limit(MAX_WORDS).toList());
    }

    /** The words of a post search: a sign alone between the others ("R740 / R750") is not looked for. */
    public static SearchWords ofPosts(String query) {
        var typed = of(query);
        var words = typed.only(word -> word.codePoints().anyMatch(Character::isLetterOrDigit));
        return words.isEmpty() ? typed : words;
    }

    public boolean isEmpty() {
        return words.isEmpty();
    }

    /** Those of at least this many letters. */
    public SearchWords from(int letters) {
        return only(word -> word.codePointCount(0, word.length()) >= letters);
    }

    /** Those of fewer letters. */
    public SearchWords under(int letters) {
        return only(word -> word.codePointCount(0, word.length()) < letters);
    }

    private SearchWords only(Predicate<String> kept) {
        return new SearchWords(words.stream().filter(kept).toList());
    }

    /** The {@code LIKE} pattern (wildcards escaped with {@code \}) that finds the word anywhere. */
    public static String likePattern(String word) {
        return "%" + word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
