package com.javaboard.service.collection;

import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** A deleted post leaves its collection; a moved one keeps its place there (shown while its new board allows it). */
@Component
class CollectionPostEvents {

    private final PostCollectionItemRepository items;

    CollectionPostEvents(PostCollectionItemRepository items) {
        this.items = items;
    }

    @EventListener
    void onArticleDeleting(ArticleDeletingEvent event) {
        items.removeArticle(event.articleId());
    }

    @EventListener
    void onArticleCopied(ArticleCopiedEvent event) {
        if (event.move()) {
            items.follow(event.sourceId(), event.copyId(), event.target().getId());
        }
    }
}
