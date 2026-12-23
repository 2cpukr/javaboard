package com.javaboard.dto.collection;

/**
 * What an author sees on their own post about site collections.
 *
 * @param title the collection it is in, {@code null} when they took it down
 * @param path  that collection's page, {@code null} while it is closed
 * @param down  they took it down, and may allow it again
 */
public record SiteCollectionPostNote(String title, String path, boolean down) {
}
