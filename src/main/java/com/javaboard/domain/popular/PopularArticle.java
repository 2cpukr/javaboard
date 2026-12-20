package com.javaboard.domain.popular;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A post on the popular post board ({@code popular_articles}), one row per post, registered as soon as it met its
 * board's criteria ({@code createdAt}). Administrators remove a post by blocking its row, so it is never registered
 * again; unblocking puts it back.
 */
@Entity
@Table(name = "popular_articles")
public class PopularArticle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false, unique = true)
    private Long articleId;

    @Column(name = "board_id", nullable = false)
    private Long boardId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PopularReason reason;

    @Column(name = "blocked_at")
    private Instant blockedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PopularArticle() {
    }

    public PopularArticle(Long articleId, Long boardId, PopularReason reason) {
        this.articleId = articleId;
        this.boardId = boardId;
        this.reason = reason;
    }

    /** The same entry for a moved post: its registration time and block go along. */
    public PopularArticle movedTo(Long articleId, Long boardId) {
        var moved = new PopularArticle(articleId, boardId, reason);
        moved.createdAt = createdAt;
        moved.blockedAt = blockedAt;
        return moved;
    }

    @PrePersist
    protected void onCreate() {
        var now = Instant.now();
        createdAt = createdAt == null ? now : createdAt;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void block() {
        blockedAt = Instant.now();
    }

    public void unblock() {
        blockedAt = null;
    }

    public Long getId() { return id; }
    public Long getArticleId() { return articleId; }
    public Long getBoardId() { return boardId; }
    public PopularReason getReason() { return reason; }
    public boolean isBlocked() { return blockedAt != null; }
    public Instant getBlockedAt() { return blockedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
