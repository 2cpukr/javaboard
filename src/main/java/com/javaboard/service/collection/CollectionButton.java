package com.javaboard.service.collection;

import com.javaboard.service.board.BoardDirectory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The "모음넣기" button of a member's own post, for the post page ({@code @collectionButton}). */
@Component("collectionButton")
public class CollectionButton {

    private final CollectionSwitch collectionSwitch;
    private final BoardDirectory boards;
    private final CollectionItems items;
    private final CollectionPosts posts;

    public CollectionButton(CollectionSwitch collectionSwitch, BoardDirectory boards, CollectionItems items,
                            CollectionPosts posts) {
        this.collectionSwitch = collectionSwitch;
        this.boards = boards;
        this.items = items;
        this.posts = posts;
    }

    /** Whether the member's post is in their collection; {@code null} when no button is shown. */
    @Transactional(readOnly = true)
    public Boolean state(String boardCode, Long articleId, boolean secret) {
        if (!collectionSwitch.enabled()
                || boards.withSettings(boardCode).filter(board -> posts.takes(board, secret)).isEmpty()) {
            return null;
        }
        return items.contains(articleId);
    }

    /** Whether any board open now lets members put its posts in. */
    @Transactional(readOnly = true)
    public boolean anyBoard() {
        return boards.all().stream().anyMatch(board -> board.open() && board.collection()
                && boards.withSettings(board.code()).filter(open -> posts.takes(open, false)).isPresent());
    }
}
