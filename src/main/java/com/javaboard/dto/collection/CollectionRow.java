package com.javaboard.dto.collection;

/**
 * A chosen post on the member's own list.
 *
 * @param shown whether its board lets it be shown now; while not, no one sees it in the collection
 */
public record CollectionRow(Long articleId, String path, String title, String board, String date, String imageUrl,
                            CollectionScope scope, boolean shown) {
}
