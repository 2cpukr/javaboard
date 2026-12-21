package com.javaboard.domain.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/** A post a member keeps (V38 {@code article_scraps}), listed on their my page; one per member and post. */
@Entity
@Table(name = "article_scraps", uniqueConstraints =
        @UniqueConstraint(name = "uq_article_scraps_user_article", columnNames = {"user_id", "article_id"}))
public class ArticleScrap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    /** The post's board (the tables of posts are partitioned by board on PostgreSQL). */
    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @Column(name = "article_id", nullable = false, updatable = false)
    private Long articleId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ArticleScrap() {
    }

    public ArticleScrap(Long userId, Long boardId, Long articleId) {
        this.userId = userId;
        this.boardId = boardId;
        this.articleId = articleId;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getBoardId() { return boardId; }
    public Long getArticleId() { return articleId; }
    public Instant getCreatedAt() { return createdAt; }
}
