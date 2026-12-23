package com.javaboard.dto.collection;

/**
 * Whose post a tile of a site collection is.
 *
 * @param collectionPath the author's own open collection, {@code null} for none
 */
public record SiteCollectionByline(String name, String collectionPath) {
}
