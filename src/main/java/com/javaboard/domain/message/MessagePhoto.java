package com.javaboard.domain.message;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attachment.StoredPicture;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A photo sent with a message ({@code message_photos}). The messages of one sending share it by their
 * {@link Message#getPhotoGroupId() photo group}; it goes with the last of them.
 */
@Entity
@Table(name = "message_photos", uniqueConstraints =
        @UniqueConstraint(name = "uk_message_photos_stored", columnNames = "stored_name"))
public class MessagePhoto extends StoredPicture {

    @Column(name = "group_id", nullable = false, updatable = false)
    private Long groupId;

    @Column(name = "original_name", nullable = false, updatable = false, length = 255)
    private String originalName;

    protected MessagePhoto() {
    }

    /** {@code file} is a stored image whose type and size are known; {@code originalName} the cleaned name it came with. */
    public MessagePhoto(Long groupId, String originalName, StoredFile file) {
        super(file);
        this.groupId = groupId;
        this.originalName = originalName;
    }

    public Long getGroupId() { return groupId; }
    public String getOriginalName() { return originalName; }
}
