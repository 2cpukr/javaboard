package com.javaboard.domain.point;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A board's points ({@code board_point_settings}, V29): whether it uses them and the points of each action (negative =
 * taken). Reading with negative points needs that many points; a deletion's points apply when authors delete their
 * own post or comment, besides taking back what writing it gave.
 */
@Entity
@Table(name = "board_point_settings")
public class BoardPointSettings {

    @Id
    @Column(name = "board_id")
    private Long boardId;

    @Column(nullable = false)
    private Boolean enabled = false;

    @Column(name = "write_points", nullable = false)
    private Integer writePoints = 0;

    @Column(name = "read_points", nullable = false)
    private Integer readPoints = 0;

    @Column(name = "comment_points", nullable = false)
    private Integer commentPoints = 0;

    @Column(name = "article_delete_points", nullable = false)
    private Integer articleDeletePoints = 0;

    @Column(name = "comment_delete_points", nullable = false)
    private Integer commentDeletePoints = 0;

    @Column(name = "recommended_points", nullable = false)
    private Integer recommendedPoints = 0;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BoardPointSettings() {
    }

    public BoardPointSettings(Long boardId) {
        this.boardId = boardId;
    }

    @PrePersist
    @PreUpdate
    protected void touch() {
        updatedAt = Instant.now();
    }

    public void change(boolean enabled, int write, int read, int comment, int articleDelete, int commentDelete,
                       int recommended) {
        this.enabled = enabled;
        this.writePoints = write;
        this.readPoints = read;
        this.commentPoints = comment;
        this.articleDeletePoints = articleDelete;
        this.commentDeletePoints = commentDelete;
        this.recommendedPoints = recommended;
    }

    public Long getBoardId() { return boardId; }
    public boolean isEnabled() { return Boolean.TRUE.equals(enabled); }
    public int getWritePoints() { return writePoints; }
    public int getReadPoints() { return readPoints; }
    public int getCommentPoints() { return commentPoints; }
    public int getArticleDeletePoints() { return articleDeletePoints; }
    public int getCommentDeletePoints() { return commentDeletePoints; }
    public int getRecommendedPoints() { return recommendedPoints; }
}
