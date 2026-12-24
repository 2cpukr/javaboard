package com.javaboard.domain.attachment;

import com.javaboard.domain.common.ImageType;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;

import java.time.Instant;

/**
 * A picture kept in the attachment folder under a random name, with its type and size and, for a wide one, a smaller
 * copy: what the tables of pictures share (editor images, comments' photos, pictures of collections). A new kind of
 * picture is an entity extending this one, a {@code StoredFileRepository} and a {@code StoredFileKind} bean.
 */
@MappedSuperclass
public abstract class StoredPicture implements HasStoredFile {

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

    protected StoredPicture() {
    }

    /** {@code file} is a stored image whose type and size are known. */
    protected StoredPicture(StoredFile file) {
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

    @Override
    public StoredFile storedFile() {
        return new StoredFile(storedName, "image", fileSize, imageType, imageWidth, imageHeight, thumbnailName);
    }

    /** The width it is shown at: its own, at most {@code max}. */
    public int widthWithin(int max) {
        return Math.min(imageWidth, max);
    }

    /** The height it is shown at when it is {@link #widthWithin} {@code max}. */
    public int heightWithin(int max) {
        return Math.max(1, (int) Math.round((double) imageHeight * widthWithin(max) / imageWidth));
    }

    @Override
    public Long getId() { return id; }
    public String getStoredName() { return storedName; }
    public ImageType getImageType() { return imageType; }
    public long getFileSize() { return fileSize; }
    public int getImageWidth() { return imageWidth; }
    public int getImageHeight() { return imageHeight; }
    public String getThumbnailName() { return thumbnailName; }
    public Instant getCreatedAt() { return createdAt; }
}
