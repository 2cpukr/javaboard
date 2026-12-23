package com.javaboard.dto.collection;

/**
 * Someone found to look after a site collection.
 *
 * @param note    what becomes of them, or why they cannot be picked
 * @param allowed whether they can be picked
 */
public record SiteCollectionManagerView(String username, String nickname, String note, boolean allowed) {
}
