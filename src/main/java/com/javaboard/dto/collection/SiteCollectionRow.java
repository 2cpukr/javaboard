package com.javaboard.dto.collection;

/**
 * A post on the screens of the 모음's managers: in it, or found to be put in.
 *
 * @param shown whether its board lets it be shown now
 * @param state whether it may be put in
 * @param addedBy the nickname of the 모음 관리자 who put it in, {@code null} when that is not known
 */
public record SiteCollectionRow(Long articleId, Long boardId, String boardCode, String path, String title, String board, String author, String date,
                                int recommends, int views, String imageUrl, CollectionScope scope, boolean shown, State state, String addedBy) {

    public enum State {
        FREE, IN,
        /** Its author took it down and has not allowed it again. */
        DOWN
    }
}
