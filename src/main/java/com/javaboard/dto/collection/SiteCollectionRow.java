package com.javaboard.dto.collection;

/**
 * A post on the screens of a site collection's manager: in the collection, or found to be put in.
 *
 * @param shown whether its board lets it be shown now
 * @param state whether it may be put in
 */
public record SiteCollectionRow(Long articleId, Long boardId, String boardCode, String path, String title, String board, String author, String date,
                                int recommends, int views, String imageUrl, CollectionScope scope, boolean shown, State state) {

    public enum State {
        FREE, IN,
        /** Its author took it down and has not allowed it again. */
        DOWN
    }
}
