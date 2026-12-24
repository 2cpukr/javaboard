package com.javaboard.domain.editor;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attachment.StoredPicture;
import jakarta.persistence.*;

/**
 * An image put into a post through the web editor ({@code editor_images}). It belongs to its uploader and board until
 * the post is saved with it ({@link #getArticleId()} then set); images never tied to a post are deleted after a day.
 * The file is stored like an attachment, under a random name outside the web folders.
 */
@Entity
@Table(name = "editor_images", uniqueConstraints =
        @UniqueConstraint(name = "uk_editor_images_stored", columnNames = "stored_name"))
public class EditorImage extends StoredPicture {

    @Column(name = "board_id", nullable = false)
    private Long boardId;

    @Column(name = "article_id")
    private Long articleId;

    @Column(name = "uploader_id")
    private Long uploaderId;

    protected EditorImage() {
    }

    /** {@code file} is a stored image whose type and size are known. */
    public EditorImage(Long boardId, Long uploaderId, StoredFile file) {
        super(file);
        this.boardId = boardId;
        this.uploaderId = uploaderId;
    }

    /** The same image in a copied post on {@code boardId} ({@code file}: its copied files), tied to that post. */
    public EditorImage copyTo(Long boardId, Long articleId, StoredFile file) {
        var copy = new EditorImage(boardId, uploaderId, file);
        copy.articleId = articleId;
        return copy;
    }

    public Long getBoardId() { return boardId; }
    public Long getArticleId() { return articleId; }
    public Long getUploaderId() { return uploaderId; }
}
