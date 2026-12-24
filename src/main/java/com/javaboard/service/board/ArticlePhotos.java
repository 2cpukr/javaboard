package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import jakarta.persistence.EntityManager;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Keeps on each saved post whether it has a picture ({@code articles.has_photo}), so its board's "사진 글만" list reads an
 * index instead of the files. A picture is what a picture list would show for the post ({@link ArticleThumbnails}: an
 * image attachment or a web editor image); pictures in comments do not count. Kept on every board, so the filter works
 * for the posts already there once a board turns it on. A copied post takes it over ({@link Article#copyOf}).
 */
@Component
class ArticlePhotos {

    private final ArticleThumbnails thumbnails;
    private final EntityManager entityManager;

    ArticlePhotos(ArticleThumbnails thumbnails, EntityManager entityManager) {
        this.thumbnails = thumbnails;
        this.entityManager = entityManager;
    }

    @EventListener
    @Order(ArticleSavedEvent.AFTER_FILES)
    @Transactional(propagation = Propagation.MANDATORY)
    public void onSaved(ArticleSavedEvent event) {
        var id = event.articleId();
        entityManager.find(Article.class, id).markPhoto(!thumbnails.of(event.board(), List.of(id)).isEmpty());
    }
}
