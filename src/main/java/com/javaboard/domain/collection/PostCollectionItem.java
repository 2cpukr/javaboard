package com.javaboard.domain.collection;

import jakarta.persistence.*;

import java.time.Instant;

/** A post in a collection, in its order: at most once in each (its author's own, and any of the site's). */
@Entity
@Table(name = "post_collection_items", uniqueConstraints =
        @UniqueConstraint(name = "uk_post_collection_items_post", columnNames = {"collection_id", "article_id"}))
public class PostCollectionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "collection_id", nullable = false, updatable = false)
    private Long collectionId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "board_id", nullable = false)
    private Long boardId;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PostCollectionItem() {
    }

    public PostCollectionItem(Long collectionId, Long articleId, Long boardId, int sortOrder) {
        this.collectionId = collectionId;
        this.articleId = articleId;
        this.boardId = boardId;
        this.sortOrder = sortOrder;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public Long getCollectionId() { return collectionId; }
    public Long getArticleId() { return articleId; }
    public Long getBoardId() { return boardId; }
    public int getSortOrder() { return sortOrder; }
}
