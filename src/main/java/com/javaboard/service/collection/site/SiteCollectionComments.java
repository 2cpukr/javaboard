package com.javaboard.service.collection.site;

import com.javaboard.domain.board.Board;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.service.board.comment.VisitorCommentRule;
import com.javaboard.service.collection.SiteCollectionSwitch;
import org.springframework.stereotype.Component;

/** The comments of a post shown in the site's 모음 while it is open are for signed-in members, wherever the post is opened. */
@Component
class SiteCollectionComments implements VisitorCommentRule {

    private final SiteCollectionRepository collections;
    private final SiteCollectionSwitch siteSwitch;

    SiteCollectionComments(SiteCollectionRepository collections, SiteCollectionSwitch siteSwitch) {
        this.collections = collections;
        this.siteSwitch = siteSwitch;
    }

    @Override
    public boolean hides(Board board, Long articleId) {
        return board.allowsCollection() && siteSwitch.enabled() && collections.isInOpen(board.getId(), articleId);
    }
}
