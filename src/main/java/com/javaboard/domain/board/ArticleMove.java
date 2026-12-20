package com.javaboard.domain.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/** Where a moved post went (V90 {@code article_moves}): its old id leads to the new post on another board. */
@Entity
@Table(name = "article_moves")
public class ArticleMove {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "old_article_id", nullable = false, updatable = false, unique = true)
    private Long oldArticleId;

    @Column(name = "new_article_id", nullable = false)
    private Long newArticleId;

    @Column(name = "new_board_id", nullable = false)
    private Long newBoardId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ArticleMove() {
    }

    public ArticleMove(Long oldArticleId, Long newArticleId, Long newBoardId) {
        this.oldArticleId = oldArticleId;
        this.newArticleId = newArticleId;
        this.newBoardId = newBoardId;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getOldArticleId() { return oldArticleId; }
    public Long getNewArticleId() { return newArticleId; }
    public Long getNewBoardId() { return newBoardId; }
}
