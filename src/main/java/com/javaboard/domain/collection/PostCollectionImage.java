package com.javaboard.domain.collection;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attachment.StoredPicture;
import jakarta.persistence.*;

/**
 * A picture of a member's collection: its logo, its banner or one in its footer. Stored like an attachment, under a
 * random name outside the web folders. A footer picture is in use once the footer is saved with it.
 */
@Entity
@Table(name = "post_collection_images", uniqueConstraints =
        @UniqueConstraint(name = "uk_post_collection_images_stored", columnNames = "stored_name"))
public class PostCollectionImage extends StoredPicture {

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

    @Column(name = "collection_id", nullable = false, updatable = false)
    private Long collectionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private Kind kind;

    @Column(name = "in_use", nullable = false)
    private Boolean inUse;

    protected PostCollectionImage() {
    }

    /** {@code file} is a stored image whose type and size are known. */
    public PostCollectionImage(Long collectionId, Kind kind, StoredFile file) {
        super(file);
        this.collectionId = collectionId;
        this.kind = kind;
        this.inUse = kind != Kind.FOOTER;
    }

    public void use() {
        inUse = true;
    }

    /** The width it is shown at: its own, at most its kind's. */
    public int shownWidth() {
        return widthWithin(kind.maxWidth());
    }

    public int shownHeight() {
        return heightWithin(kind.maxWidth());
    }

    public Long getCollectionId() { return collectionId; }
    public boolean isInUse() { return Boolean.TRUE.equals(inUse); }
    public Kind getKind() { return kind; }
}
