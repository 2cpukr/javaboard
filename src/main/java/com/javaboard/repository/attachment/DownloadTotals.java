package com.javaboard.repository.attachment;

/** How many files someone took since a moment, and their size in all (files deleted since count without size). */
public record DownloadTotals(long count, long bytes) {
}
