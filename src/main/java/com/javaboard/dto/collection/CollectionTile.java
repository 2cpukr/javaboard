package com.javaboard.dto.collection;

/**
 * One post on a collection's page.
 *
 * @param opening  the start of its text; {@code null} when the viewer would not see the text by opening it for free
 * @param imageUrl its picture, {@code null} for none (or like {@code opening})
 * @param scope    who can read it, only for the collection's own member
 * @param authorId who wrote it (for the server only)
 */
public record CollectionTile(Long articleId, String path, String title, String board, String boardCode, String date, String opening,
                             String imageUrl, CollectionScope scope, Long authorId) {
}
