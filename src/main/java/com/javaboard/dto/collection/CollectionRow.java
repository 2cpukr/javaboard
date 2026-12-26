package com.javaboard.dto.collection;

/**
 * A post of the member's on the lists of their collection's page: chosen, or one they may choose.
 *
 * @param shown whether its board lets it be shown now; while not, no one sees it in the collection
 * @param in    whether it is in the collection
 */
public record CollectionRow(Long articleId, String boardCode, String path, String title, String board, String date, String imageUrl,
                            CollectionScope scope, boolean shown, boolean in) {
}
