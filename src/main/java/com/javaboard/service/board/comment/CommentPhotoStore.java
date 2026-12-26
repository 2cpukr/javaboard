package com.javaboard.service.board.comment;

import com.javaboard.domain.board.Board;
import com.javaboard.service.storage.FileToSend;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.Optional;

/**
 * Where comments' photos are kept ({@link com.javaboard.domain.board.CommentImage}): the attachment module stores
 * them like its files. The board module decides who may put and see one ({@link CommentMedia}).
 */
public interface CommentPhotoStore {

    /**
     * Stores the member's picture for a comment on the board (the board's file size, the member's daily upload quota;
     * refusals are 400s on {@code photo}). Returns the new photo's id; its files go again if the transaction rolls back.
     */
    Long store(Board board, Long memberId, MultipartFile file);

    /** Deletes these photos (no comment points at them any more), their files once the transaction commits. */
    void delete(Collection<Long> imageIds);

    /** A copy of the photo and its files for a copied comment; null when its file is missing. */
    Long duplicate(Long imageId, int imageWidth);

    /** The photo to show (its small copy when {@code small}), sent as {@code baseName}; empty when gone. */
    Optional<FileToSend> send(Long imageId, boolean small, String baseName);

    /** The photo as it was uploaded; empty when gone. */
    Optional<FileToSend> original(Long imageId, String baseName);
}
