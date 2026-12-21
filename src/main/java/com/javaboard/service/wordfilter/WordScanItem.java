package com.javaboard.service.wordfilter;

import java.time.Instant;

/**
 * One saved text to search: the text checked, the name shown for it (a post's title, a nickname), where it is (a
 * board's name, or empty), the site path that opens it, when it was written, and the board whose managers alone may read
 * it ({@code null}: no one is kept from it).
 */
public record WordScanItem(String text, String title, String place, String link, Instant at,
                           Long closedBoardId) {

    /** A text no one is kept from. */
    public WordScanItem(String text, String title, String place, String link, Instant at) {
        this(text, title, place, link, at, null);
    }
}
