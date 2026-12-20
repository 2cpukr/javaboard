package com.javaboard.service.wordfilter;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Reads every row newest first in pages by id ({@code id < before}, no OFFSET) for a {@link WordScanSource}, so a
 * search never holds more than one page, and rests a moment between pages so other requests keep the database.
 */
public final class WordScanPages {

    /** Rows read at a time. */
    public static final int PAGE = 500;
    /** The rest between two pages, in milliseconds. */
    static final long PAUSE_MILLIS = 20;

    private WordScanPages() {
    }

    /**
     * Hands every row to {@code visitor} as an item until it answers {@code false}.
     *
     * @param page  the rows below an id, newest first, at most the given number
     * @param id    a row's id
     * @param item  the row as an item to search
     * @return how many rows were handed over
     */
    public static <T> int scan(BiFunction<Long, Integer, List<T>> page, Function<T, Long> id,
                               Function<T, WordScanItem> item, Predicate<WordScanItem> visitor) {
        var count = 0;
        var before = Long.MAX_VALUE;
        while (true) {
            var rows = page.apply(before, PAGE);
            for (var row : rows) {
                count++;
                if (!visitor.test(item.apply(row))) {
                    return count;
                }
            }
            if (rows.size() < PAGE) {
                return count;
            }
            before = id.apply(rows.getLast());
            rest();
        }
    }

    private static void rest() {
        try {
            Thread.sleep(PAUSE_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Word scan interrupted", e);
        }
    }
}
