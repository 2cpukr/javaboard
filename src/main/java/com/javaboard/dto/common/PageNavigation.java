package com.javaboard.dto.common;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Page links under a list: {@code 이전 1 … 11 12 13 14 [15] 16 17 18 19 … 30 다음}.
 * Up to {@value #WINDOW} page numbers are shown around the current page; the first and last page are
 * always reachable, with "…" where pages are skipped. A phone has room for {@value #NEAR} numbers on one line
 * ({@link #near}): {@code 이전 13 14 [15] 16 17 다음}. All page numbers are 1-based.
 *
 * @param pages         the page numbers shown in the middle window, in order
 * @param leadingGap    whether "…" goes between page 1 and the window
 * @param trailingGap   whether "…" goes between the window and the last page
 */
public record PageNavigation(int current, int total, boolean showFirst, boolean leadingGap, List<Integer> pages,
                             boolean trailingGap, boolean showLast) {

    public static final int WINDOW = 9;
    private static final int NEAR = 5;

    /** The last page a list looks for: the rows before it can still be counted in an {@code int}, a thousand to a page. */
    private static final int LAST = Integer.MAX_VALUE / 1_000;

    /**
     * The zero-based index of a 1-based page number from a request ({@code ?page=}); 0 or less is the first page, and
     * numbers beyond any list are the page {@value #LAST}.
     */
    public static int index(int page) {
        return Math.clamp(page, 1, LAST) - 1;
    }

    /** {@code current} is clamped to {@code 1..total}; {@code total} below 1 is treated as 1. */
    public static PageNavigation of(int current, int total) {
        int last = Math.max(total, 1);
        int page = Math.clamp(current, 1, last);
        int start = Math.max(1, page - WINDOW / 2);
        int end = Math.min(last, start + WINDOW - 1);
        start = Math.max(1, end - WINDOW + 1);
        return new PageNavigation(page, last, start > 1, start > 2,
                IntStream.rangeClosed(start, end).boxed().toList(), end < last - 1, end < last);
    }

    public boolean hasPrevious() {
        return current > 1;
    }

    public boolean hasNext() {
        return current < total;
    }

    /** Whether the page is one of the {@value #NEAR} around the current one, fewer only when there are fewer pages. */
    public boolean near(int page) {
        int start = Math.clamp(current - NEAR / 2, 1, Math.max(1, total - NEAR + 1));
        return page >= start && page < start + NEAR;
    }
}
