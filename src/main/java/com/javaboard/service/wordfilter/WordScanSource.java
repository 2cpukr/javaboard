package com.javaboard.service.wordfilter;

import java.util.function.Predicate;

/**
 * Something already saved that the administrator can search for banned words ({@link WordScanService}): posts,
 * comments and nicknames. Each module adds a bean for its own data, so the word filter does not read other modules'
 * tables.
 */
public interface WordScanSource {

    /** The key the admin screen sends, e.g. {@code article}. */
    String kind();

    /** What it is called on the admin screen, e.g. "글". */
    String label();

    /** The list its text is checked against (allowed words are exceptions as always). */
    WordFilterList list();

    /** Where it comes in the admin screen's choices. */
    int order();

    /**
     * Hands every item, newest first, to {@code visitor} until it answers {@code false} (runs in the background).
     *
     * @return how many items were handed over
     */
    int scan(Predicate<WordScanItem> visitor);
}
