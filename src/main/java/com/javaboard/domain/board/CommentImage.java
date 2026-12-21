package com.javaboard.domain.board;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.common.ImageType;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * A comment's photo ({@code comment_images}), pointed at by its comment ({@code article_comments.image_id}). The file
 * is stored like an attachment, under a random name outside the web folders, and goes with its comment.
 */
@Entity
@Table(name = "comment_images", uniqueConstraints =
        @UniqueConstraint(name = "uk_comment_images_stored", columnNames = "stored_name"))
public class CommentImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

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

    protected CommentImage() {
    }

    /** {@code file} is a stored image whose type and size are known. */
    public CommentImage(StoredFile file) {
        this.storedName = file.storedName();
        this.imageType = file.imageType();
        this.fileSize = file.size();
        this.imageWidth = file.width();
        this.imageHeight = file.height();
        this.thumbnailName = file.thumbnailName();
    }

    /** What is stored for it, to copy it or make its smaller copy. */
    public StoredFile storedFile() {
        return new StoredFile(storedName, "image", fileSize, imageType, imageWidth, imageHeight, thumbnailName);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getStoredName() { return storedName; }
    public String getThumbnailName() { return thumbnailName; }
    public int getImageWidth() { return imageWidth; }
    public int getImageHeight() { return imageHeight; }
}
