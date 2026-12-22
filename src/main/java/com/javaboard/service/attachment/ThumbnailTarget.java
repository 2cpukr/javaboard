package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.StoredFile;

import java.util.Optional;

/**
 * Files of one kind whose pictures get their smaller copies after they are saved ({@link ThumbnailQueue}): post
 * attachments, comments' photos, web editor images. A new kind is a new bean.
 */
public interface ThumbnailTarget {

    /** Post attachments. */
    String ATTACHMENT = "ATTACHMENT";
    /** Comments' photos. */
    String COMMENT = "COMMENT";
    /** Web editor images. */
    String EDITOR = "EDITOR";

    /** The name its jobs carry (at most 16 characters). */
    String kind();

    /** The file as stored; empty when it is gone. */
    Optional<StoredFile> file(Long id);

    /** Puts the board-width copy on the file's row; false when the row is gone or already has one. */
    boolean attach(Long id, String thumbnailName);
}
