package com.javaboard.domain.collection;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * An author's 글 내리기 요청 (V129) for one site collection their post was in; it left at once. While one of a post's has not
 * been {@link #allow allowed} again, no site collection takes the post. {@code siteCollectionId} is {@code null} once that
 * collection is deleted.
 */
@Entity
@Table(name = "site_collection_takedowns")
public class SiteCollectionTakedown {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "site_collection_id")
    private Long siteCollectionId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "board_id", nullable = false)
    private Long boardId;

    /** Whether the collection's manager has looked at the list since. */
    @Column(name = "is_seen", nullable = false)
    private Boolean seen = false;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "allowed_at")
    private Instant allowedAt;

    protected SiteCollectionTakedown() {
    }

    public SiteCollectionTakedown(Long siteCollectionId, Long articleId, Long boardId) {
        this.siteCollectionId = siteCollectionId;
        this.articleId = articleId;
        this.boardId = boardId;
    }

    @PrePersist
    protected void onCreate() {
        requestedAt = Instant.now();
    }

    public void allow(Instant now) {
        allowedAt = now;
    }

    public Long getId() { return id; }
    public Long getSiteCollectionId() { return siteCollectionId; }
    public Long getArticleId() { return articleId; }
    public Long getBoardId() { return boardId; }
    public boolean isSeen() { return Boolean.TRUE.equals(seen); }
    public Instant getRequestedAt() { return requestedAt; }
    public boolean isAllowed() { return allowedAt != null; }
}
