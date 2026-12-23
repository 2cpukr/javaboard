package com.javaboard.service.collection;

import com.javaboard.domain.board.Board;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.service.board.comment.VisitorCommentRule;
import org.springframework.stereotype.Component;

/** The comments of a post shown in an open collection are for signed-in members, wherever the post is opened. */
@Component
class CollectionComments implements VisitorCommentRule {

    private final PostCollectionRepository collections;
    private final CollectionSwitch collectionSwitch;

    CollectionComments(PostCollectionRepository collections, CollectionSwitch collectionSwitch) {
        this.collections = collections;
        this.collectionSwitch = collectionSwitch;
    }

    @Override
    public boolean hides(Board board, Long articleId) {
        return board.allowsCollection() && collectionSwitch.enabled()
                && collections.findBoardOfOpenItem(articleId).filter(board.getId()::equals).isPresent();
    }
}
