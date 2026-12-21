package com.javaboard.domain.editor;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.common.ImageType;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * An image put into a post through the web editor ({@code editor_images}). It belongs to its uploader and board until
 * the post is saved with it ({@link #getArticleId()} then set); images never tied to a post are deleted after a day.
 * The file is stored like an attachment, under a random name outside the web folders.
 */
@Entity
@Table(name = "editor_images", uniqueConstraints =
        @UniqueConstraint(name = "uk_editor_images_stored", columnNames = "stored_name"))
public class EditorImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "board_id", nullable = false)
    private Long boardId;

    @Column(name = "article_id")
    private Long articleId;

    @Column(name = "uploader_id")
    private Long uploaderId;

    @Column(name = "stored_name", nullable = false, length = 64)
    private String storedName;

    @Enumerated(EnumType.STRING)
    @Column(name = "image_type", nullable = false, length = 10)
    private ImageType imageType;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "image_width", nullable = false)
    private Integer imageWidth;

    @Column(name = "image_height", nullable = false)
    private Integer imageHeight;

    @Column(name = "thumbnail_name", length = 64)
    private String thumbnailName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EditorImage() {
    }

    /** {@code file} is a stored image whose type and size are known. */
    public EditorImage(Long boardId, Long uploaderId, StoredFile file) {
        this.boardId = boardId;
        this.uploaderId = uploaderId;
        this.storedName = file.storedName();
        this.imageType = file.imageType();
        this.fileSize = file.size();
        this.imageWidth = file.width();
        this.imageHeight = file.height();
        this.thumbnailName = file.thumbnailName();
    }

    /** The same image in a copied post on {@code boardId} ({@code file}: its copied files), tied to that post. */
    public EditorImage copyTo(Long boardId, Long articleId, StoredFile file) {
        var copy = new EditorImage(boardId, uploaderId, file);
        copy.articleId = articleId;
        return copy;
    }

    /** What is stored for it, to copy it. */
    public StoredFile storedFile() {
        return new StoredFile(storedName, "image", fileSize, imageType, imageWidth, imageHeight, thumbnailName);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getBoardId() { return boardId; }
    public Long getArticleId() { return articleId; }
    public Long getUploaderId() { return uploaderId; }
    public String getStoredName() { return storedName; }
    public ImageType getImageType() { return imageType; }
    public long getFileSize() { return fileSize; }
    public int getImageWidth() { return imageWidth; }
    public int getImageHeight() { return imageHeight; }
    public String getThumbnailName() { return thumbnailName; }
    public Instant getCreatedAt() { return createdAt; }
}
