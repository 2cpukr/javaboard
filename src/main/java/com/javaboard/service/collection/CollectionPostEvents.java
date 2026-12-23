package com.javaboard.service.collection;

import com.javaboard.repository.collection.CollectionVisitStatRepository;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** A deleted post leaves its collection with its numbers; a moved one keeps its place there (shown while its new board allows it). */
@Component
class CollectionPostEvents {

    private final PostCollectionItemRepository items;
    private final CollectionVisitStatRepository visits;

    CollectionPostEvents(PostCollectionItemRepository items, CollectionVisitStatRepository visits) {
        this.items = items;
        this.visits = visits;
    }

    @EventListener
    void onArticleDeleting(ArticleDeletingEvent event) {
        items.removeArticle(event.articleId());
        visits.removeArticle(event.articleId());
    }

    @EventListener
    void onArticleCopied(ArticleCopiedEvent event) {
        if (event.move()) {
            items.follow(event.sourceId(), event.copyId(), event.target().getId());
            visits.follow(event.sourceId(), event.copyId());
        }
    }
}
