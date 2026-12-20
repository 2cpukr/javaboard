package com.javaboard.service.wordfilter;

/** A kind of saved text the admin screen offers to search ({@link WordScanSource}), for its check boxes. */
public record WordScanKind(String kind, String label, String listTitle) {
}
