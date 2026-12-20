package com.javaboard.service.wordfilter;

import java.time.Instant;

/**
 * One saved text to search: the text checked, the name shown for it (a post's title, a nickname), where it is (a
 * board's name, or empty), the site path that opens it, and when it was written.
 */
public record WordScanItem(String text, String title, String place, String link, Instant at) {
}
