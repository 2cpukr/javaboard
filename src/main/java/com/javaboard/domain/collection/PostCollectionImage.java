package com.javaboard.domain.collection;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.common.ImageType;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * A picture of a member's collection: its logo, its banner or one in its footer. Stored like an attachment, under a
 * random name outside the web folders. A footer picture is in use once the footer is saved with it.
 */
@Entity
@Table(name = "post_collection_images", uniqueConstraints =
        @UniqueConstraint(name = "uk_post_collection_images_stored", columnNames = "stored_name"))
public class PostCollectionImage {

    /** What a picture is for, and how wide it is shown at most (pixels). */
    public enum Kind {
        LOGO(400), BANNER(1600), FOOTER(800);

        private final int maxWidth;

        Kind(int maxWidth) {
            this.maxWidth = maxWidth;
        }

        public int maxWidth() {
            return maxWidth;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "collection_id", nullable = false, updatable = false)
    private Long collectionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private Kind kind;

    @Column(name = "in_use", nullable = false)
    private Boolean inUse;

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

    protected PostCollectionImage() {
    }

    /** {@code file} is a stored image whose type and size are known. */
    public PostCollectionImage(Long collectionId, Kind kind, StoredFile file) {
        this.collectionId = collectionId;
        this.kind = kind;
        this.inUse = kind != Kind.FOOTER;
        this.storedName = file.storedName();
        this.imageType = file.imageType();
        this.fileSize = file.size();
        this.imageWidth = file.width();
        this.imageHeight = file.height();
        this.thumbnailName = file.thumbnailName();
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public void use() {
        inUse = true;
    }

    public StoredFile storedFile() {
        return new StoredFile(storedName, "image", fileSize, imageType, imageWidth, imageHeight, thumbnailName);
    }

    /** The width it is shown at: its own, at most its kind's. */
    public int shownWidth() {
        return Math.min(imageWidth, kind.maxWidth());
    }

    public int shownHeight() {
        return Math.max(1, (int) Math.round((double) imageHeight * shownWidth() / imageWidth));
    }

    public Long getId() { return id; }
    public Long getCollectionId() { return collectionId; }
    public boolean isInUse() { return Boolean.TRUE.equals(inUse); }
    public Kind getKind() { return kind; }
    public String getStoredName() { return storedName; }
    public String getThumbnailName() { return thumbnailName; }
}
