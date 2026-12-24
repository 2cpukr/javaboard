package com.javaboard.domain.attachment;

import com.javaboard.domain.common.ImageType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * One file of a post (V22 {@code article_attachments}). The file is kept outside the web folders under
 * {@code storedName}; {@code originalName} is only the name it is downloaded as. Images (recognized by their content)
 * carry their type and size, and {@code thumbnailName} when a smaller copy was made.
 */
@Entity
@Table(name = "article_attachments", uniqueConstraints =
        @UniqueConstraint(name = "uk_article_attachments_stored", columnNames = "stored_name"))
public class ArticleAttachment implements HasStoredFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false, updatable = false)
    private Long articleId;

    /** The post's board (V25): the tables of posts are partitioned by board on PostgreSQL. */
    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @Column(nullable = false)
    private Integer position;

    @Column(name = "stored_name", nullable = false, updatable = false, length = 64)
    private String storedName;

    @Column(name = "original_name", nullable = false, updatable = false)
    private String originalName;

    @Column(name = "file_size", nullable = false, updatable = false)
    private Long fileSize;

    @Enumerated(EnumType.STRING)
    @Column(name = "image_type", updatable = false, length = 10)
    private ImageType imageType;

    @Column(name = "image_width", updatable = false)
    private Integer imageWidth;

    @Column(name = "image_height", updatable = false)
    private Integer imageHeight;

    @Column(name = "thumbnail_name", length = 64)
    private String thumbnailName;

    @Column(name = "download_count", nullable = false)
    private Long downloadCount = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ArticleAttachment() {
    }

    public ArticleAttachment(Long boardId, Long articleId, int position, StoredFile file) {
        this.boardId = boardId;
        this.articleId = articleId;
        this.position = position;
        this.storedName = file.storedName();
        this.originalName = file.originalName();
        this.fileSize = file.size();
        this.imageType = file.imageType();
        this.imageWidth = file.width();
        this.imageHeight = file.height();
        this.thumbnailName = file.thumbnailName();
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public void moveTo(int position) {
        this.position = position;
    }

    @Override
    public StoredFile storedFile() {
        return new StoredFile(storedName, originalName, fileSize, imageType, imageWidth, imageHeight, thumbnailName);
    }

    @Override
    public Long getId() { return id; }
    public Long getArticleId() { return articleId; }
    public int getPosition() { return position; }
    public String getStoredName() { return storedName; }
    public String getOriginalName() { return originalName; }
    public long getFileSize() { return fileSize; }
    public ImageType getImageType() { return imageType; }
    public boolean isImage() { return imageType != null; }
    public Integer getImageWidth() { return imageWidth; }
    public Integer getImageHeight() { return imageHeight; }
    public String getThumbnailName() { return thumbnailName; }
    public long getDownloadCount() { return downloadCount; }
    public Instant getCreatedAt() { return createdAt; }
}
