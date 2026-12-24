package com.javaboard.domain.board;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attachment.StoredPicture;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A comment's photo ({@code comment_images}), pointed at by its comment ({@code article_comments.image_id}). The file
 * is stored like an attachment, under a random name outside the web folders, and goes with its comment.
 */
@Entity
@Table(name = "comment_images", uniqueConstraints =
        @UniqueConstraint(name = "uk_comment_images_stored", columnNames = "stored_name"))
public class CommentImage extends StoredPicture {

    protected CommentImage() {
    }

    /** {@code file} is a stored image whose type and size are known. */
    public CommentImage(StoredFile file) {
        super(file);
    }
}
