package com.javaboard.service.collection.site;

import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** What an author asked for goes with their post: gone when it is deleted, kept in force when it is moved. */
@Component
class SiteCollectionEvents {

    private final SiteCollectionTakedownRepository takedowns;

    SiteCollectionEvents(SiteCollectionTakedownRepository takedowns) {
        this.takedowns = takedowns;
    }

    @EventListener
    void onArticleDeleting(ArticleDeletingEvent event) {
        takedowns.removeArticle(event.articleId());
    }

    @EventListener
    void onArticleCopied(ArticleCopiedEvent event) {
        if (event.move()) {
            takedowns.follow(event.sourceId(), event.copyId(), event.target().getId());
        }
    }
}
