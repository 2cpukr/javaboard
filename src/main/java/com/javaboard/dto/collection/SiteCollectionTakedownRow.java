package com.javaboard.dto.collection;

/**
 * An author's 글 내리기 요청 on the manager's list.
 *
 * @param fresh   not seen by the manager before
 * @param allowed the author allowed the post again
 * @param addable it may be put in again now
 */
public record SiteCollectionTakedownRow(Long articleId, Long boardId, String boardCode, String path, String title, String board, String author,
                                        String imageUrl, String requestedAt, boolean fresh, boolean allowed, boolean addable) {
}
