package com.javaboard.service.wordfilter;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Reads rows newest first in pages by id ({@code id < before}, no OFFSET) for a {@link WordScanSource}, so a search
 * never holds more than one page.
 */
public final class WordScanPages {

    /** Rows read at a time. */
    public static final int PAGE = 500;

    private WordScanPages() {
    }

    /**
     * Hands up to {@code cap} rows to {@code visitor} as items until it answers {@code false}.
     *
     * @param page  the rows below an id, newest first, at most the given number
     * @param id    a row's id
     * @param item  the row as an item to search
     * @return how many rows were handed over
     */
    public static <T> int scan(int cap, BiFunction<Long, Integer, List<T>> page, Function<T, Long> id,
                               Function<T, WordScanItem> item, Predicate<WordScanItem> visitor) {
        var count = 0;
        var before = Long.MAX_VALUE;
        while (count < cap) {
            var rows = page.apply(before, Math.min(PAGE, cap - count));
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
        }
        return count;
    }
}
