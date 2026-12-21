package com.javaboard.service.attachment;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.CommentImage;
import com.javaboard.repository.board.CommentImageRepository;
import com.javaboard.service.board.comment.CommentPhotoStore;
import com.javaboard.service.storage.FileToSend;
import com.javaboard.service.storage.LocalFiles;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.Optional;

/** Comments' photos kept like attachments (random names outside the web folders, a smaller copy of wide ones). */
@Component
class CommentPhotos implements CommentPhotoStore {

    private final CommentImageRepository images;
    private final ImageUploads uploads;
    private final AttachmentLimits limits;
    private final AttachmentStore store;
    private final ThumbnailQueue thumbnails;

    CommentPhotos(CommentImageRepository images, ImageUploads uploads, AttachmentLimits limits, AttachmentStore store,
                  ThumbnailQueue thumbnails) {
        this.images = images;
        this.uploads = uploads;
        this.limits = limits;
        this.store = store;
        this.thumbnails = thumbnails;
    }

    @Override
    public Long store(Board board, Long memberId, MultipartFile file) {
        int width = board.getAttachments().imageWidth();
        var stored = uploads.store(file, memberId, limits.maxBytes(board.getAttachments()), width, "photo");
        return keep(new CommentImage(stored), width);
    }

    @Override
    public void delete(Collection<Long> imageIds) {
        var gone = images.findAllById(imageIds);
        if (!gone.isEmpty()) {
            images.deleteAllInBatch(gone);
            gone.forEach(image -> LocalFiles.deleteAfterCommit(store.paths(image.getStoredName(), image.getThumbnailName())));
        }
    }

    @Override
    public Long duplicate(Long imageId, int imageWidth) {
        return images.findById(imageId).flatMap(image -> {
            try {
                return store.duplicate(image.storedFile());
            } catch (IOException e) {
                throw new UncheckedIOException("Could not copy a comment's photo", e);
            }
        }).map(file -> keep(new CommentImage(file), imageWidth)).orElse(null);
    }

    @Override
    public Optional<FileToSend> send(Long imageId, boolean small, String baseName) {
        return images.findById(imageId)
                .flatMap(image -> store.picture(image.getStoredName(), image.getThumbnailName(), small, baseName));
    }

    /** Saves the photo's row; one saved without its smaller copy (the server was busy) gets it later. */
    private Long keep(CommentImage image, int width) {
        var saved = images.save(image);
        thumbnails.later(CommentThumbnailTarget.KIND, saved.getId(), saved.storedFile(), width);
        return saved.getId();
    }
}
